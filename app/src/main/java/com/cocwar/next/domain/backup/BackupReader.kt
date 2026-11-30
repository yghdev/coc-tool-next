package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.WarType
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/**
 * 备份 ZIP 的防御式读取与完整校验（PRD 7.1 / 7.2 / 7.3 / FR-8.2 第 1 段）。
 *
 * 读取规则（PRD 7.1，全部为硬约束）：
 * - 只按名取 `events.csv` / `members.csv` / `roster.csv` / `meta.json`，其余条目一律忽略；
 * - 条目名含路径分隔符（`/`、`\`）或 `..` ⇒ 忽略该条目（防目录穿越）；
 * - 四个目标条目**同名重复** ⇒ [BackupFailureReason.DUPLICATE_ENTRY]；
 * - 缺少 `events.csv` ⇒ [BackupFailureReason.MISSING_EVENTS_CSV]；
 * - 缺少 `members.csv` / `roster.csv` 允许，按空处理；
 * - `meta.json` 缺失 / 损坏 / 编码非法 ⇒ `meta = null`，不影响导入；
 * - 单个条目解压后 > 100 MB 或目标条目累计 > 200 MB ⇒
 *   [BackupFailureReason.ZIP_TOO_LARGE]（边读边计数，不先整包读入内存）；
 * - 不是 ZIP / 压缩包损坏 ⇒ [BackupFailureReason.NOT_ZIP]。
 *
 * 内容校验（PRD 7.2 / 7.3 / 8.2）：
 * - 三张 CSV 任一格式不合格（列数、数值越界、枚举非法、引号未闭合、非 UTF-8）⇒
 *   [BackupFailureReason.INVALID_CSV]；
 * - 事件ID 重复、成员行引用不存在的事件、同场 rank 重复、类型与进攻槽位不符 ⇒
 *   [BackupFailureReason.INVALID_CSV]；
 * - `events.csv` 只有表头 / 0 行 ⇒ [BackupFailureReason.EMPTY_EVENTS_CSV]；
 * - `meta.counts` 与解析结果不一致 ⇒ warning（不阻断，PRD 7.3）；
 * - `meta.formatVersion` > 当前支持版本 ⇒ [BackupContent.formatVersionWarning]
 *   （仍然尝试导入，PRD 7.3）。
 *
 * 任何失败都返回 [BackupParseOutcome.Failure]，**绝不返回半份 content**（PRD 8.2）。
 * 本方法**不关闭**调用方的 [input]。
 */
object BackupReader {

    /** 单条目解压上限：100 MB（PRD 7.1）。 */
    internal const val MAX_ENTRY_BYTES: Long = 100L * 1024 * 1024

    /** 目标条目累计上限：200 MB（PRD 7.1）。 */
    internal const val MAX_TOTAL_BYTES: Long = 200L * 1024 * 1024

    private const val BUFFER_SIZE = 8192

    private val TARGET_ENTRIES = setOf(
        BackupWriter.ENTRY_EVENTS,
        BackupWriter.ENTRY_MEMBERS,
        BackupWriter.ENTRY_ROSTER,
        BackupWriter.ENTRY_META,
    )

    fun read(input: InputStream): BackupParseOutcome =
        read(input, MAX_ENTRY_BYTES, MAX_TOTAL_BYTES)

    /** 与 [read] 相同，但允许测试注入更小的资源上限。 */
    internal fun read(
        input: InputStream,
        maxEntryBytes: Long,
        maxTotalBytes: Long,
    ): BackupParseOutcome {
        val entries = LinkedHashMap<String, ByteArray>()
        var totalBytes = 0L
        try {
            val zip = ZipInputStream(BufferedInputStream(input))
            var sawEntry = false
            while (true) {
                val entry = zip.nextEntry ?: break
                sawEntry = true
                val name = entry.name
                if (name == null || name !in TARGET_ENTRIES || isUnsafeEntryName(name)) {
                    zip.closeEntry()
                    continue
                }
                if (name in entries) {
                    return failure(
                        BackupFailureReason.DUPLICATE_ENTRY,
                        "备份包中存在重复文件「$name」，无法判断以哪份为准（PRD 7.1）",
                    )
                }
                val buffer = ByteArrayOutputStream()
                val chunk = ByteArray(BUFFER_SIZE)
                var entryBytes = 0L
                while (true) {
                    val read = zip.read(chunk)
                    if (read < 0) break
                    entryBytes += read
                    totalBytes += read
                    if (entryBytes > maxEntryBytes || totalBytes > maxTotalBytes) {
                        return failure(
                            BackupFailureReason.ZIP_TOO_LARGE,
                            "备份文件异常大，可能已损坏（PRD 7.1）",
                        )
                    }
                    buffer.write(chunk, 0, read)
                }
                entries[name] = buffer.toByteArray()
                zip.closeEntry()
            }
            if (!sawEntry) {
                return failure(BackupFailureReason.NOT_ZIP, "不是有效的 ZIP 备份文件")
            }
        } catch (e: ZipException) {
            return failure(BackupFailureReason.NOT_ZIP, "不是有效的 ZIP 备份文件或压缩包已损坏")
        } catch (e: IOException) {
            return failure(BackupFailureReason.IO_ERROR, "读取备份文件失败：${e.message}")
        }

        return buildContent(entries)
    }

    // ---------------------------------------------------------------------
    // 内容解码与校验
    // ---------------------------------------------------------------------

    private fun buildContent(entries: Map<String, ByteArray>): BackupParseOutcome {
        val warnings = mutableListOf<String>()

        val meta = entries[BackupWriter.ENTRY_META]?.let { bytes ->
            decodeUtf8(bytes)?.let(BackupMetaCodec::decodeOrNull)
        }
        // 容错 + 整场跳过的启用条件（PRD 第 10 章）：只有历史/外来备份（formatVersion > 1）。
        //
        // meta 缺失本身不是「宽松」的理由：PRD 7.6 只要求「meta.json 缺失 ⇒ meta = null，正常导入」，
        // 即在**数据完好**时不因缺 meta 而拒绝；自家 v1 备份的数据损坏仍应整体报错，
        // 否则用户会得到一份「悄悄少了几场」的库（PRD FR-8.2 的幂等与可恢复性都依赖严格校验）。
        val tolerant = (meta?.formatVersion ?: 1) > 1

        val eventsBytes = entries[BackupWriter.ENTRY_EVENTS]
            ?: return failure(
                BackupFailureReason.MISSING_EVENTS_CSV,
                "备份中缺少 events.csv：这不是本工具的备份文件（PRD 7.1）",
            )
        val eventsResult = decodeTable(
            eventsBytes,
            BackupWriter.ENTRY_EVENTS,
            warnings,
            { text -> BackupCsvCodec.decodeEvents(text, tolerant = tolerant) },
        )
            ?: return failure(BackupFailureReason.INVALID_CSV, "events.csv 不是合法的 UTF-8 文本")
        eventsResult.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "events.csv 解析失败：$message")
        }
        val skipped = linkedMapOf<String, SkippedEvent>()
        eventsResult.rowErrors.forEach { rowError ->
            val key = rowError.eventKey
            if (key != null) {
                skipped[key] = SkippedEvent(key, null, "events.csv 该行无法解析：${rowError.message}")
            } else {
                warnings += "events.csv：${rowError.message}"
            }
        }
        val events = eventsResult.rows
        if (events.isEmpty()) {
            return failure(
                BackupFailureReason.EMPTY_EVENTS_CSV,
                "events.csv 只有表头或没有数据行：备份中没有可导入的战报（PRD 7.1）",
            )
        }
        val duplicateEventKeys = events.groupBy { it.eventKey }.filterValues { it.size > 1 }.keys
        if (duplicateEventKeys.isNotEmpty()) {
            return failure(
                BackupFailureReason.INVALID_CSV,
                "events.csv 事件ID 重复：${duplicateEventKeys.take(3).joinToString("、")}（PRD 7.2）",
            )
        }

        val membersResult = entries[BackupWriter.ENTRY_MEMBERS]?.let { bytes ->
            decodeTable(bytes, BackupWriter.ENTRY_MEMBERS, warnings) { text ->
                BackupCsvCodec.decodeMembers(text, tolerant = tolerant)
            }
                ?: return failure(BackupFailureReason.INVALID_CSV, "members.csv 不是合法的 UTF-8 文本")
        }
        membersResult?.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "members.csv 解析失败：$message")
        }
        membersResult?.rowErrors?.forEach { rowError ->
            val key = rowError.eventKey ?: return@forEach
            skipped.putIfAbsent(key, SkippedEvent(key, null, "该场成员行无法解析：${rowError.message}"))
        }
        val members = membersResult?.rows.orEmpty()

        val rosterResult = entries[BackupWriter.ENTRY_ROSTER]?.let { bytes ->
            decodeTable(bytes, BackupWriter.ENTRY_ROSTER, warnings) { text ->
                BackupCsvCodec.decodeRoster(text, tolerant = tolerant)
            }
                ?: return failure(BackupFailureReason.INVALID_CSV, "roster.csv 不是合法的 UTF-8 文本")
        }
        rosterResult?.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "roster.csv 解析失败：$message")
        }
        rosterResult?.rowErrors?.forEach { rowError ->
            warnings += "roster.csv：${rowError.message}（该行已跳过）"
        }
        val roster = rosterResult?.rows.orEmpty()

        val formatVersionWarning = meta?.takeIf { it.formatVersion > CURRENT_BACKUP_FORMAT_VERSION }?.let { highVersion ->
            "该备份由更新版本生成（formatVersion=${highVersion.formatVersion} > 当前 $CURRENT_BACKUP_FORMAT_VERSION），" +
                "可能有内容无法还原（PRD 7.3）"
        }
        meta?.counts?.let { declared ->
            val actual = BackupCounts(events.size, members.size, roster.size)
            if (declared != actual) {
                warnings += "meta.json 的 counts 与备份内容不一致" +
                    "（meta: ${declared.events}/${declared.members}/${declared.roster}，" +
                    "实际: ${actual.events}/${actual.members}/${actual.roster}），仅提示（PRD 7.3）"
            }
        }

        // 历史数据规范化（PRD 第 10 章）：联赛轮次按创建时间重排、场内排名按行序重排。
        val normalized = BackupNormalizer.normalize(
            events = events,
            members = members,
            repairRanks = tolerant,
        )
        val finalEvents = normalized.events
        val finalMembers = normalized.members

        // 逐场校验：异常场次整场跳过（半场数据会污染参战率等口径），其余正常导入。
        val eventProblems = collectEventProblems(
            events = finalEvents,
            members = finalMembers,
            requireMembers = finalMembers.isNotEmpty(),
        )
        if (!tolerant) {
            val unknownRefs = finalMembers.map { it.eventKey }.distinct() - finalEvents.map { it.eventKey }.toSet()
            if (unknownRefs.isNotEmpty()) {
                return failure(
                    BackupFailureReason.INVALID_CSV,
                    "members.csv 引用了不存在的事件ID：${unknownRefs.first()}（PRD 7.2）",
                )
            }
        }
        if (!tolerant && eventProblems.isNotEmpty()) {
            val (firstKey, firstReason) = eventProblems.entries.first()
            return failure(BackupFailureReason.INVALID_CSV, "事件 $firstKey：$firstReason")
        }
        eventProblems.forEach { (eventKey, reason) ->
            skipped.putIfAbsent(eventKey, SkippedEvent(eventKey, null, reason))
        }
        val keptEvents = finalEvents.filterNot { it.eventKey in skipped }
        val keptKeys = keptEvents.map { it.eventKey }.toSet()
        val keptMembers = finalMembers.filter { it.eventKey in keptKeys }
        if (keptEvents.isEmpty()) {
            return failure(
                BackupFailureReason.EMPTY_EVENTS_CSV,
                "备份中 ${finalEvents.size} 场战报全部存在数据异常，没有可导入的内容",
            )
        }

        val nameByKey = finalEvents.associate { it.eventKey to it.eventName }
        val enrichedSkips = skipped.values.map { skip ->
            if (skip.eventName != null) skip else skip.copy(eventName = nameByKey[skip.eventKey])
        }

        val content = try {
            BackupContent(
                events = keptEvents,
                members = keptMembers,
                roster = roster,
                meta = meta,
                formatVersionWarning = formatVersionWarning,
                repairs = normalized.repairs,
                skippedEvents = enrichedSkips,
            )
        } catch (e: IllegalArgumentException) {
            return failure(BackupFailureReason.INVALID_CSV, "备份内容不合法：${e.message}")
        }
        return BackupParseOutcome.Success(content = content, warnings = warnings)
    }

    /** 解码单张表（可选表用 null 表示缺文件）；文本非法 UTF-8 返回 null。 */
    private fun <T> decodeTable(
        bytes: ByteArray,
        tableName: String,
        warnings: MutableList<String>,
        decoder: (String) -> CsvDecodeResult<T>,
    ): CsvDecodeResult<T>? {
        val text = decodeUtf8(bytes) ?: return null
        val result = decoder(text)
        warnings += result.warnings.map { warning -> "$tableName：$warning" }
        return result
    }

    /**
     * 逐场校验（PRD 7.2 / FR-1.3）：返回「事件key → 跳过原因」。
     *
     * 一场里只要有一处说不通就整场跳过：半场数据会让参战率、场均星数等口径失真。
     */
    private fun collectEventProblems(
        events: List<EventsCsvRow>,
        members: List<MembersCsvRow>,
        requireMembers: Boolean,
    ): Map<String, String> {
        val problems = linkedMapOf<String, String>()
        val typeByKey = events.associate { it.eventKey to it.type }
        val seenRanks = HashSet<Pair<String, Int>>()
        val membersByEvent = members.groupBy { it.eventKey }

        for (member in members) {
            val type = typeByKey[member.eventKey] ?: continue
            if (!seenRanks.add(member.eventKey to member.rank)) {
                problems.putIfAbsent(
                    member.eventKey,
                    "同一场内排名重复（排名 ${member.rank}）",
                )
            }
            val slotProblem = when (type) {
                WarType.WAR -> if (member.attack1 == null || member.attack2 == null) {
                    "部落战成员缺少进攻槽位（排名 ${member.rank}）"
                } else {
                    null
                }
                WarType.LEAGUE -> if (member.attack1 == null || member.attack2 != null) {
                    "联赛成员进攻槽位不符（排名 ${member.rank}）"
                } else {
                    null
                }
            }
            slotProblem?.let { problems.putIfAbsent(member.eventKey, it) }
        }
        // members.csv 本身可以整份缺失（PRD 7.1 允许只导入 events），
        // 只有「文件里有成员数据、却完全没有这一场」才算异常。
        if (requireMembers) {
            for (event in events) {
                if (membersByEvent[event.eventKey].isNullOrEmpty()) {
                    problems.putIfAbsent(event.eventKey, "该场没有任何成员数据")
                }
            }
        }
        return problems
    }

    private fun decodeUtf8(bytes: ByteArray): String? = runCatching {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    }.getOrNull()

    private fun isUnsafeEntryName(name: String): Boolean =
        name.contains('/') || name.contains('\\') || name.contains("..")

    private fun failure(reason: BackupFailureReason, message: String): BackupParseOutcome.Failure =
        BackupParseOutcome.Failure(reason = reason, message = message)
}
