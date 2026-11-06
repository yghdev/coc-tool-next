package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 三张备份 CSV 的编解码（PRD 7.2 / 7.6）。
 *
 * 冻结列序（不得改名/换序，新列只能追加在末尾）：
 * - events.csv（8 列）：事件ID,事件名,类型,轮次,总星数,总摧毁率,是否样例,创建时间
 * - members.csv（14 列）：事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率,
 *   进攻1对手序号,进攻2对手序号,成员ID,原始名字,进攻1原始星数,进攻2原始星数,关联状态
 * - roster.csv（6 列）：昵称,职位,在册,加入时间,成员ID,排序
 *
 * 通用规则（PRD 7.2）：UTF-8 带 BOM、行尾 `\n`、RFC 4180 转义、空值写空串、
 * 布尔 `1`/`0`、枚举 wire value、数字十进制整数、时间 epoch 毫秒。
 *
 * 解码按**列下标**取值，缺列按 PRD 7.2 / 7.6 兜底（额外列忽略）：
 * - members 缺「进攻1/2对手序号」列 ⇒ 对手序号 = 本人排名（按对位处理）；
 * - members 缺「原始名字」列 ⇒ 取成员名；缺「关联状态」⇒ confirmed；
 * - members 缺「进攻N原始星数」⇒ null；缺「成员ID」⇒ null（data 层按名字匹配）；
 * - roster 缺「加入时间」⇒ null（未知）；缺「排序」⇒ 按文件行序 1..N。
 *
 * 任何一行不合格都返回 `error != null` 且 `rows` 为空——失败不返回半份数据。
 */
/** 行级解析错误（容错模式下不中断整表，交给上层按「整场跳过」处理）。 */
data class CsvRowError(
    val rowNumber: Int,
    /** 尽可能从该行第 1 列取的 事件ID；取不到为 null。 */
    val eventKey: String?,
    val message: String,
)

data class CsvDecodeResult<T>(
    val rows: List<T>,
    val warnings: List<String> = emptyList(),
    val error: String? = null,
    /** 容错模式下被跳过的行（PRD 第 10 章历史迁移：不让一行坏数据堵死整份备份）。 */
    val rowErrors: List<CsvRowError> = emptyList(),
) {
    init {
        require(error == null || rows.isEmpty()) { "解码失败时不得返回任何行（不产出半份数据）" }
    }
}

object BackupCsvCodec {

    private val EVENTS_HEADER = listOf(
        "事件ID", "事件名", "类型", "轮次", "总星数", "总摧毁率", "是否样例", "创建时间",
    )
    private val MEMBERS_HEADER = listOf(
        "事件ID", "排名", "成员名", "职位", "总星数",
        "进攻1摧毁率", "进攻2摧毁率", "进攻1对手序号", "进攻2对手序号",
        "成员ID", "原始名字", "进攻1原始星数", "进攻2原始星数", "关联状态",
    )
    private val ROSTER_HEADER = listOf("昵称", "职位", "在册", "加入时间", "成员ID", "排序")

    /** events.csv 少一列就没有稳定键/时间，无法还原（PRD 7.2 冻结列）。 */
    private const val EVENTS_MIN_COLUMNS = 8

    /** members.csv 最少到「进攻2摧毁率」；之后的列按 7.6 兜底。 */
    private const val MEMBERS_MIN_COLUMNS = 7

    /** roster.csv 最少到「在册」；加入时间/成员ID/排序按 7.2 / 7.6 兜底。 */
    private const val ROSTER_MIN_COLUMNS = 3

    // ---------------------------------------------------------------------
    // 编码
    // ---------------------------------------------------------------------

    fun encodeEvents(rows: List<EventsCsvRow>): String =
        BackupCsvText.encodeTable(EVENTS_HEADER, rows.map(::eventFields))

    fun encodeMembers(rows: List<MembersCsvRow>): String =
        BackupCsvText.encodeTable(MEMBERS_HEADER, rows.map(::memberFields))

    fun encodeRoster(rows: List<RosterCsvRow>): String =
        BackupCsvText.encodeTable(ROSTER_HEADER, rows.map(::rosterFields))

    // ---------------------------------------------------------------------
    // 解码
    // ---------------------------------------------------------------------

    fun decodeEvents(text: String, tolerant: Boolean = false): CsvDecodeResult<EventsCsvRow> =
        decodeTable(text, EVENTS_HEADER, EVENTS_MIN_COLUMNS, { emptyList() }, tolerant, ::parseEvent)

    fun decodeMembers(text: String, tolerant: Boolean = false): CsvDecodeResult<MembersCsvRow> =
        decodeTable(text, MEMBERS_HEADER, MEMBERS_MIN_COLUMNS, ::warningsForMembers, tolerant, ::parseMember)

    fun decodeRoster(text: String, tolerant: Boolean = false): CsvDecodeResult<RosterCsvRow> =
        decodeTable(text, ROSTER_HEADER, ROSTER_MIN_COLUMNS, ::warningsForRoster, tolerant, ::parseRoster)

    // ---------------------------------------------------------------------
    // 三表字段（编码与 logicalHash 共用；PRD 7.2 列序 / 7.7 全部列）
    // ---------------------------------------------------------------------

    internal fun eventFields(row: EventsCsvRow): List<String> = listOf(
        row.eventKey,
        row.eventName,
        row.type.wireValue,
        row.round.toString(),
        row.clanTotalStars.toString(),
        row.clanTotalDestruction,
        if (row.isSample) "1" else "0",
        row.createdAt.toString(),
    )

    internal fun memberFields(row: MembersCsvRow): List<String> = listOf(
        row.eventKey,
        row.rank.toString(),
        row.playerName,
        row.role.wireValue,
        row.totalStars.toString(),
        row.attack1?.destruction?.toString() ?: "",
        row.attack2?.destruction?.toString() ?: "",
        row.attack1?.opponentRank?.toString() ?: "",
        row.attack2?.opponentRank?.toString() ?: "",
        row.memberKey ?: "",
        row.rawName ?: "",
        row.attack1?.rawStars?.toString() ?: "",
        row.attack2?.rawStars?.toString() ?: "",
        row.linkStatus.wireValue,
    )

    internal fun rosterFields(row: RosterCsvRow): List<String> = listOf(
        row.nickname,
        row.role.wireValue,
        if (row.inRoster) "1" else "0",
        row.joinedAt?.toString() ?: "",
        row.memberKey ?: "",
        row.sortOrder?.toString() ?: "",
    )

    // ---------------------------------------------------------------------
    // 通用解码
    // ---------------------------------------------------------------------

    /**
     * @param warningsForColumns 收到第一条数据记录的列数，返回「缺列兜底」提示。
     * @param parse 行解析器；抛 [CsvRowException] 表示该行不合格。
     */
    private fun <T> decodeTable(
        text: String,
        header: List<String>,
        minColumns: Int,
        warningsForColumns: (Int) -> List<String>,
        tolerant: Boolean,
        parse: (cells: List<String>, dataRowNumber: Int) -> T,
    ): CsvDecodeResult<T> {
        val records = (
            try {
                BackupCsvText.parseRecords(text)
            } catch (e: CsvRowException) {
                return CsvDecodeResult(emptyList(), emptyList(), e.message)
            }
            ).filterNot { record -> record.size == 1 && record[0].isBlank() }
        if (records.isEmpty()) return CsvDecodeResult(emptyList(), emptyList(), null)

        val start = if (records.first().firstOrNull() == header.first()) 1 else 0
        val rows = ArrayList<T>(records.size)
        val rowErrors = ArrayList<CsvRowError>()
        for (index in start until records.size) {
            val cells = records[index]
            val dataRowNumber = index - start + 1
            if (cells.size < minColumns) {
                val message = "第 $dataRowNumber 行数据列数不足：${cells.size} < $minColumns（PRD 7.2）"
                if (!tolerant) return CsvDecodeResult(emptyList(), emptyList(), message)
                rowErrors += CsvRowError(dataRowNumber, cells.firstOrNull()?.takeIf { it.isNotBlank() }, message)
                continue
            }
            val row = try {
                parse(cells, dataRowNumber)
            } catch (e: CsvRowException) {
                if (!tolerant) return CsvDecodeResult(emptyList(), emptyList(), e.message)
                rowErrors += CsvRowError(
                    dataRowNumber,
                    cells.firstOrNull()?.takeIf { it.isNotBlank() },
                    e.message.orEmpty(),
                )
                continue
            } catch (e: IllegalArgumentException) {
                val message = "第 $dataRowNumber 行数据不合法：${e.message}"
                if (!tolerant) return CsvDecodeResult(emptyList(), emptyList(), message)
                rowErrors += CsvRowError(
                    dataRowNumber,
                    cells.firstOrNull()?.takeIf { it.isNotBlank() },
                    message,
                )
                continue
            }
            rows.add(row)
        }
        val warnings = if (start < records.size) warningsForColumns(records[start].size) else emptyList()
        return CsvDecodeResult(rows, warnings, null, rowErrors)
    }

    // ---------------------------------------------------------------------
    // 单行解析
    // ---------------------------------------------------------------------

    private fun parseEvent(cells: List<String>, rowNumber: Int): EventsCsvRow {
        val eventKey = BackupCsvText.requiredText(cells, 0, "事件ID", rowNumber)
        val eventName = BackupCsvText.requiredText(cells, 1, "事件名", rowNumber)
        val typeText = BackupCsvText.requiredText(cells, 2, "类型", rowNumber)
        val type = WarType.fromWire(typeText)
            ?: throw CsvRowException("第 $rowNumber 行「类型」非法：$typeText")
        val round = BackupCsvText.requiredInt(cells, 3, "轮次", rowNumber)
        // 历史备份（formatVersion 3）的联赛轮次可能是 0 或错位（旧格式转换 bug，实测 2026-07
        // 六场写成 4,5,6,0,5,0）。这里只拦「明显越界」，具体修正交给 BackupNormalizer
        // 按「自然月 + 创建时间」重排，并在迁移报告里逐条列出。
        val roundValid = when (type) {
            WarType.WAR -> round == 0
            WarType.LEAGUE -> round in 0..7
        }
        if (!roundValid) {
            // 历史备份（formatVersion 3）里联赛轮次可能是 0 或错位（旧格式转换 bug），
            // 这里只拦「明显越界」，由 BackupNormalizer 按创建时间重排并在报告里说明。
            throw CsvRowException("第 $rowNumber 行轮次越界：type=${type.wireValue}, round=$round")
        }
        val clanTotalStars = BackupCsvText.requiredInt(cells, 4, "总星数", rowNumber)
        if (clanTotalStars < 0) throw CsvRowException("第 $rowNumber 行「总星数」不能为负：$clanTotalStars")
        val destruction = BackupCsvText.requiredText(cells, 5, "总摧毁率", rowNumber)
        val isSample = BackupCsvText.requiredBoolean(cells, 6, "是否样例", rowNumber)
        val createdAt = BackupCsvText.requiredLong(cells, 7, "创建时间", rowNumber)
        if (createdAt <= 0L) throw CsvRowException("第 $rowNumber 行「创建时间」必须为正数：$createdAt")
        return EventsCsvRow(
            eventKey = eventKey,
            eventName = eventName,
            type = type,
            round = round,
            clanTotalStars = clanTotalStars,
            clanTotalDestruction = destruction,
            isSample = isSample,
            createdAt = createdAt,
        )
    }

    private fun parseMember(cells: List<String>, rowNumber: Int): MembersCsvRow {
        val eventKey = BackupCsvText.requiredText(cells, 0, "事件ID", rowNumber)
        val rank = BackupCsvText.requiredInt(cells, 1, "排名", rowNumber)
        if (rank < 1) throw CsvRowException("第 $rowNumber 行「排名」必须 ≥ 1：$rank")
        val playerName = BackupCsvText.requiredText(cells, 2, "成员名", rowNumber)
        val roleText = BackupCsvText.requiredText(cells, 3, "职位", rowNumber)
        val role = Role.fromWire(roleText)
            ?: throw CsvRowException("第 $rowNumber 行「职位」非法：$roleText")
        val totalStars = BackupCsvText.requiredInt(cells, 4, "总星数", rowNumber)
        if (totalStars < 0) throw CsvRowException("第 $rowNumber 行「总星数」不能为负：$totalStars")

        val attack1 = parseAttack(cells, 5, 7, 11, rowNumber, rank, "进攻1")
        val attack2 = parseAttack(cells, 6, 8, 12, rowNumber, rank, "进攻2")
        val memberKey = BackupCsvText.optionalText(cells, 9)
        // PRD 7.2：缺「原始名字」列时取成员名兜底（消歧后缀不可逆，绝不猜）。
        val rawName = BackupCsvText.optionalText(cells, 10) ?: playerName
        val linkStatusText = BackupCsvText.optionalText(cells, 13)
        val linkStatus = if (linkStatusText == null) {
            LinkStatus.CONFIRMED
        } else {
            LinkStatus.fromWire(linkStatusText)
                ?: throw CsvRowException("第 $rowNumber 行「关联状态」非法：$linkStatusText")
        }

        return MembersCsvRow(
            eventKey = eventKey,
            rank = rank,
            playerName = playerName,
            role = role,
            totalStars = totalStars,
            attack1 = attack1,
            attack2 = attack2,
            memberKey = memberKey,
            rawName = rawName,
            linkStatus = linkStatus,
        )
    }

    /**
     * 解析一个进攻槽位。
     *
     * - 摧毁率为空 ⇒ 该槽位不存在（`BackupAttackRow` 为 null）；
     * - 对手序号列**整列缺失**时按 PRD 7.6 兜底为本人排名；列存在但单元格为空 ⇒ null（未记录）；
     * - 原始星数可空，越界即坏行。
     */
    private fun parseAttack(
        cells: List<String>,
        destructionIndex: Int,
        opponentIndex: Int,
        rawStarsIndex: Int,
        rowNumber: Int,
        ownRank: Int,
        slotLabel: String,
    ): BackupAttackRow? {
        val destruction = BackupCsvText.optionalInt(cells, destructionIndex, "${slotLabel}摧毁率", rowNumber)
        if (destruction == null) {
            val hasExtra = BackupCsvText.optionalInt(cells, opponentIndex, "${slotLabel}对手序号", rowNumber) != null ||
                BackupCsvText.optionalInt(cells, rawStarsIndex, "${slotLabel}原始星数", rowNumber) != null
            if (hasExtra) {
                throw CsvRowException("第 $rowNumber 行$slotLabel 缺少摧毁率，却填了对手序号或原始星数")
            }
            return null
        }
        if (destruction !in 0..100) {
            throw CsvRowException("第 $rowNumber 行${slotLabel}摧毁率越界：$destruction（应 0..100）")
        }
        val opponentRank = if (opponentIndex < cells.size) {
            BackupCsvText.optionalInt(cells, opponentIndex, "${slotLabel}对手序号", rowNumber)
        } else {
            ownRank
        }
        if (opponentRank != null && opponentRank !in 1..50) {
            throw CsvRowException("第 $rowNumber 行${slotLabel}对手序号越界：$opponentRank（应 1..50）")
        }
        val rawStars = BackupCsvText.optionalInt(cells, rawStarsIndex, "${slotLabel}原始星数", rowNumber)
        if (rawStars != null && rawStars !in 0..3) {
            throw CsvRowException("第 $rowNumber 行${slotLabel}原始星数越界：$rawStars（应 0..3）")
        }
        return BackupAttackRow(destruction = destruction, opponentRank = opponentRank, rawStars = rawStars)
    }

    private fun parseRoster(cells: List<String>, rowNumber: Int): RosterCsvRow {
        val nickname = BackupCsvText.requiredText(cells, 0, "昵称", rowNumber)
        val roleText = BackupCsvText.requiredText(cells, 1, "职位", rowNumber)
        val role = Role.fromWire(roleText)
            ?: throw CsvRowException("第 $rowNumber 行「职位」非法：$roleText")
        val inRoster = BackupCsvText.requiredBoolean(cells, 2, "在册", rowNumber)
        val joinedAt = BackupCsvText.optionalLong(cells, 3, "加入时间", rowNumber)
        if (joinedAt != null && joinedAt <= 0L) {
            throw CsvRowException("第 $rowNumber 行「加入时间」必须为正数：$joinedAt")
        }
        val memberKey = BackupCsvText.optionalText(cells, 4)
        // PRD 7.2：缺「排序」列时按文件行序 1..N 生成。
        val sortOrder = BackupCsvText.optionalInt(cells, 5, "排序", rowNumber) ?: rowNumber
        if (sortOrder < 0) throw CsvRowException("第 $rowNumber 行「排序」不能为负：$sortOrder")
        return RosterCsvRow(
            nickname = nickname,
            role = role,
            inRoster = inRoster,
            joinedAt = joinedAt,
            memberKey = memberKey,
            sortOrder = sortOrder,
        )
    }

    // ---------------------------------------------------------------------
    // 缺列兜底提示（PRD 7.2 / 7.6）
    // ---------------------------------------------------------------------

    private fun warningsForMembers(columnCount: Int): List<String> {
        val warnings = mutableListOf<String>()
        if (columnCount < 9) {
            warnings += "members.csv 缺少「进攻1/2对手序号」列，已按本人排名兜底（PRD 7.6）"
        }
        if (columnCount < 11) {
            warnings += "members.csv 缺少「原始名字」列，已按成员名兜底（PRD 7.2）"
        }
        if (columnCount < 14) {
            warnings += "members.csv 缺少「关联状态」列，已按 confirmed 处理（PRD 7.2）"
        }
        return warnings
    }

    private fun warningsForRoster(columnCount: Int): List<String> {
        val warnings = mutableListOf<String>()
        if (columnCount < 4) {
            warnings += "roster.csv 缺少「加入时间」列，入册时间视为未知（PRD 7.6）"
        }
        if (columnCount < 5) {
            warnings += "roster.csv 缺少「成员ID」列，将按昵称匹配旧身份（PRD 7.2）"
        }
        if (columnCount < 6) {
            warnings += "roster.csv 缺少「排序」列，已按文件行序 1..N 生成（PRD 7.2）"
        }
        return warnings
    }
}
