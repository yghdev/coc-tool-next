package com.cocwar.next.domain.imports.parse

/**
 * 数值体检与 `-1` 哨兵处理（PRD FR-1.2 / FR-1.4 / 6.8）。
 *
 * 两条规则同时成立：
 * - PRD FR-1.2：越界**只提示不阻断**；
 * - 冻结契约 `ImportDraftRow` / `ImportDraftAttack` 的 init 仍是严格值域，
 *   因此越界值必须**夹到最近合法边界**并写 WARNING，草稿永不违反契约。
 *
 * `-1` 是「看不清」哨兵，不是业务数据（PRD FR-1.4）：
 * - 星数 / 摧毁率原样保留 `-1`，由预览层归零；
 * - 对手序号 `-1` 转成 null（未记录）；
 * - 每出现一处会回调 `onUnclear`，用于统计 `unclearCellCount`。
 *
 * 内部工具，不属于对外契约。
 */
internal object ImportValueSanitizer {

    const val UNCLEAR: Int = -1
    const val MAX_STARS: Int = 6
    const val MAX_DESTRUCTION: Int = 100
    const val MAX_OPPONENT_RANK: Int = 50

    /** 星数：`-1` 保留，>6 夹到 6，其它负数按 0 并告警。 */
    fun stars(value: Int, lineNumber: Int, warn: (String) -> Unit, onUnclear: () -> Unit): Int {
        if (value == UNCLEAR) {
            onUnclear()
            return UNCLEAR
        }
        if (value < 0) {
            warn("第 $lineNumber 行总星数 $value 为负数（只有 -1 表示看不清），已按 0 处理")
            return 0
        }
        if (value > MAX_STARS) {
            warn("第 $lineNumber 行总星数 $value 超出 0..$MAX_STARS，已按 $MAX_STARS 处理")
            return MAX_STARS
        }
        return value
    }

    /** 摧毁率：`-1` 保留，>100 夹到 100，其它负数按 0 并告警。 */
    fun destruction(
        value: Int,
        lineNumber: Int,
        columnLabel: String,
        warn: (String) -> Unit,
        onUnclear: () -> Unit,
    ): Int {
        if (value == UNCLEAR) {
            onUnclear()
            return UNCLEAR
        }
        if (value < 0) {
            warn("第 $lineNumber 行$columnLabel $value 为负数（只有 -1 表示看不清），已按 0 处理")
            return 0
        }
        if (value > MAX_DESTRUCTION) {
            warn("第 $lineNumber 行$columnLabel $value 超出 0..$MAX_DESTRUCTION，已按 $MAX_DESTRUCTION 处理")
            return MAX_DESTRUCTION
        }
        return value
    }

    /** 对手序号：`-1` / 0 / 负数都转 null（未记录），>50 夹到 50 并告警。 */
    fun opponent(
        value: Int,
        lineNumber: Int,
        columnLabel: String,
        warn: (String) -> Unit,
        onUnclear: () -> Unit,
    ): Int? {
        if (value == UNCLEAR) {
            onUnclear()
            return null
        }
        if (value == 0) {
            // 0 = 未记录对手，按设计静默按对位处理，不算异常提示。
            return null
        }
        if (value < 0) {
            warn("第 $lineNumber 行$columnLabel $value 不在 1..$MAX_OPPONENT_RANK，已按未记录处理")
            return null
        }
        if (value > MAX_OPPONENT_RANK) {
            warn(
                "第 $lineNumber 行$columnLabel $value 超出 1..$MAX_OPPONENT_RANK，" +
                    "已按 $MAX_OPPONENT_RANK 处理",
            )
            return MAX_OPPONENT_RANK
        }
        return value
    }
}