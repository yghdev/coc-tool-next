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

        val eventsBytes = entries[BackupWriter.ENTRY_EVENTS]
            ?: return failure(
                BackupFailureReason.MISSING_EVENTS_CSV,
                "备份中缺少 events.csv：这不是本工具的备份文件（PRD 7.1）",
            )
        val eventsResult = decodeTable(eventsBytes, BackupWriter.ENTRY_EVENTS, warnings, BackupCsvCodec::decodeEvents)
            ?: return failure(BackupFailureReason.INVALID_CSV, "events.csv 不是合法的 UTF-8 文本")
        eventsResult.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "events.csv 解析失败：$message")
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
            decodeTable(bytes, BackupWriter.ENTRY_MEMBERS, warnings, BackupCsvCodec::decodeMembers)
                ?: return failure(BackupFailureReason.INVALID_CSV, "members.csv 不是合法的 UTF-8 文本")
        }
        membersResult?.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "members.csv 解析失败：$message")
        }
        val members = membersResult?.rows.orEmpty()

        val rosterResult = entries[BackupWriter.ENTRY_ROSTER]?.let { bytes ->
            decodeTable(bytes, BackupWriter.ENTRY_ROSTER, warnings, BackupCsvCodec::decodeRoster)
                ?: return failure(BackupFailureReason.INVALID_CSV, "roster.csv 不是合法的 UTF-8 文本")
        }
        rosterResult?.error?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, "roster.csv 解析失败：$message")
        }
        val roster = rosterResult?.rows.orEmpty()

        val meta = entries[BackupWriter.ENTRY_META]?.let { bytes ->
            decodeUtf8(bytes)?.let(BackupMetaCodec::decodeOrNull)
        }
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
        val historicalFormat = (meta?.formatVersion ?: 1) > 1
        val normalized = BackupNormalizer.normalize(
            events = events,
            members = members,
            repairRanks = historicalFormat,
        )
        val finalEvents = normalized.events
        val finalMembers = normalized.members

        validateMembers(finalEvents, finalMembers)?.let { message ->
            return failure(BackupFailureReason.INVALID_CSV, message)
        }

        val content = try {
            BackupContent(
                events = finalEvents,
                members = finalMembers,
                roster = roster,
                meta = meta,
                formatVersionWarning = formatVersionWarning,
                repairs = normalized.repairs,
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

    /** 跨行校验（PRD 7.2 / FR-1.3）；返回 null 表示通过。 */
    private fun validateMembers(events: List<EventsCsvRow>, members: List<MembersCsvRow>): String? {
        val eventTypes = events.associate { it.eventKey to it.type }
        val rankKeys = HashSet<Pair<String, Int>>()
        for (member in members) {
            val type = eventTypes[member.eventKey]
                ?: return "members.csv 引用了不存在的事件ID：${member.eventKey}（PRD 7.2）"
            if (!rankKeys.add(member.eventKey to member.rank)) {
                return "members.csv 同一场排名重复：事件 ${member.eventKey}，排名 ${member.rank}（PRD 7.2）"
            }
            when (type) {
                WarType.WAR -> if (member.attack1 == null || member.attack2 == null) {
                    return "部落战成员必须有两个进攻槽位（空刀占位 0）：" +
                        "事件 ${member.eventKey} 排名 ${member.rank}（PRD FR-1.3）"
                }
                WarType.LEAGUE -> if (member.attack1 == null || member.attack2 != null) {
                    return "联赛成员只能有一个进攻槽位：" +
                        "事件 ${member.eventKey} 排名 ${member.rank}（PRD FR-1.3）"
                }
            }
        }
        return null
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
