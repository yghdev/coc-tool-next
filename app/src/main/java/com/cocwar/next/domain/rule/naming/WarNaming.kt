package com.cocwar.next.domain.rule.naming

import com.cocwar.next.domain.model.WarType

/**
 * 符合 SAABBCC 规范的战报名（PRD 4.3）。
 *
 * @property type 由首位 S 决定：`0` = 部落战，`1` = 联赛；
 * @property year 完整年份。规范只保留后两位（AA = `00..99`），
 *   因此本契约支持的年份窗口是 [WarNaming.MIN_YEAR]..[WarNaming.MAX_YEAR]（2000..2099），
 *   解析时 AA 一律还原为 `20AA`；
 * @property month 月份 `01..12`（BB）；
 * @property sequence 序号（CC）：部落战 `01..99`，联赛 `01..07`。
 */
data class StandardWarName(
    val type: WarType,
    val year: Int,
    val month: Int,
    val sequence: Int,
) {
    init {
        require(year in WarNaming.MIN_YEAR..WarNaming.MAX_YEAR) {
            "战报名年份必须在 ${WarNaming.MIN_YEAR}..${WarNaming.MAX_YEAR}：$year"
        }
        require(month in 1..12) { "战报名月份必须在 1..12：$month" }
        require(sequence in 1..WarNaming.maxSequence(type)) {
            "序列号超出类型上限（${type.wireValue} 最大 ${WarNaming.maxSequence(type)}）：$sequence"
        }
    }
}

/**
 * 战报名命名规范 SAABBCC（PRD 4.3）。
 *
 * | 位 | 含义 | 取值 |
 * | -- | ---- | ---- |
 * | S  | 类型 | `0` = 部落战，`1` = 联赛 |
 * | AA | 年份后两位 | `00..99` |
 * | BB | 月份 | `01..12` |
 * | CC | 序号 | 部落战 `01..99`；联赛 `01..07` |
 *
 * 生成规则：部落战取当月已有最大值 +1；联赛取当月**尚未使用的最小序号**（1→7），
 * 7 场已满时禁止再新建并提示「本月联赛已满 7 场」（PRD 4.3 / 4.3.1）。
 * 非标准名允许存在（历史数据里的旧编码名），不做强制改名；解析失败返回 null，
 * 界面回退显示原名。
 */
object WarNaming {

    /** 规范战报名固定 7 位。 */
    const val LENGTH: Int = 7

    /** 年份只保留后两位，因此契约支持 2000..2099。 */
    const val MIN_YEAR: Int = 2000
    const val MAX_YEAR: Int = 2099

    /** 序号上限（PRD 4.3：CC 两位）。 */
    const val WAR_MAX_SEQUENCE: Int = 99

    /** 联赛每自然月最多 7 场（PRD 4.3.1）。 */
    const val LEAGUE_MAX_SEQUENCE: Int = 7

    /** 某类型的序号上限（PRD 4.3）。 */
    fun maxSequence(type: WarType): Int = when (type) {
        WarType.WAR -> WAR_MAX_SEQUENCE
        WarType.LEAGUE -> LEAGUE_MAX_SEQUENCE
    }

    /** 生成 7 位标准战报名；入参越界直接拒绝（对应 PRD 4.3 的取值表）。 */
    fun format(year: Int, month: Int, sequence: Int, type: WarType): String {
        require(year in MIN_YEAR..MAX_YEAR) { "年份必须在 $MIN_YEAR..$MAX_YEAR：$year" }
        require(month in 1..12) { "月份必须在 1..12：$month" }
        require(sequence in 1..maxSequence(type)) {
            "序列号超出类型上限（${type.wireValue} 最大 ${maxSequence(type)}）：$sequence"
        }
        return buildString(LENGTH) {
            append(if (type == WarType.WAR) '0' else '1')
            append((year % 100).toString().padStart(2, '0'))
            append(month.toString().padStart(2, '0'))
            append(sequence.toString().padStart(2, '0'))
        }
    }

    /**
     * 解析标准战报名（PRD 4.3）。
     *
     * 非标准名（长度不是 7、含非数字、S 不是 0/1、月份非法、
     * 联赛 CC ∉ `01..07`、部落战 CC ∉ `01..99`）一律返回 null，由界面回退显示原名。
     */
    fun parse(name: String): StandardWarName? {
        if (name.length != LENGTH || name.any { it !in '0'..'9' }) return null
        val type = when (name[0]) {
            '0' -> WarType.WAR
            '1' -> WarType.LEAGUE
            else -> return null
        }
        val year = MIN_YEAR + name.substring(1, 3).toInt()
        val month = name.substring(3, 5).toInt()
        if (month !in 1..12) return null
        val sequence = name.substring(5, 7).toInt()
        if (sequence !in 1..maxSequence(type)) return null
        return StandardWarName(type = type, year = year, month = month, sequence = sequence)
    }

    /**
     * 当月下一个部落战序号 = 当月标准部落战名的最大 CC + 1；当月没有则 1（PRD 4.3）。
     *
     * - 只考虑解析成功、类型为部落战、年份与月份都匹配的名字；非标准名忽略；
     * - 当最大值为 99 时返回 100，表示「本契约的两位 CC 已用尽」，
     *   调用方应拒绝新建（[format] 会拒绝 100）。
     */
    fun nextWarSequence(existingNamesInMonth: List<String>, year: Int, month: Int): Int {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        val maxUsed = existingNamesInMonth
            .mapNotNull(::parse)
            .filter { it.type == WarType.WAR && it.year == year && it.month == month }
            .maxOfOrNull { it.sequence }
            ?: 0
        return maxUsed + 1
    }

    /**
     * 当月下一个联赛场次 = 尚未使用的最小序号（1..7）；7 场已满返回 null（PRD 4.3 / 4.3.1）。
     *
     * 只考虑解析成功、类型为联赛、年份与月份都匹配的名字；非标准名忽略。
     */
    fun nextLeagueRound(existingNamesInMonth: List<String>, year: Int, month: Int): Int? {
        require(month in 1..12) { "月份必须在 1..12：$month" }
        val usedSequences = existingNamesInMonth
            .mapNotNull(::parse)
            .filter { it.type == WarType.LEAGUE && it.year == year && it.month == month }
            .map { it.sequence }
            .toHashSet()
        return (1..LEAGUE_MAX_SEQUENCE).firstOrNull { it !in usedSequences }
    }
}
