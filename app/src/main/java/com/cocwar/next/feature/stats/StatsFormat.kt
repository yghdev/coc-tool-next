package com.cocwar.next.feature.stats

import java.util.Locale

/**
 * 统计页的纯格式化工具（与 domain 口径无关，只负责数字 → 展示字符串）。
 *
 * 百分比一律保留 1 位小数、Locale 无关；占比 0..1，百分数 0..100（PRD 6.8 零分母已由 domain 归零）。
 */
object StatsFormat {

    /** 比率 0..1 → `"62.5%"`。 */
    fun formatRatio(ratio: Double): String =
        String.format(Locale.ROOT, "%.1f%%", (ratio * 100).coerceIn(0.0, 100.0))

    /** 已是百分数 0..100 → `"87.5%"`。 */
    fun formatPercent(percent: Double): String =
        String.format(Locale.ROOT, "%.1f%%", percent.coerceIn(0.0, 100.0))

    /** 场均星等小数 → `"2.5"`（保留 1 位；整数不带多余小数点）。 */
    fun formatAverage(value: Double): String {
        val rounded = String.format(Locale.ROOT, "%.1f", value)
        return if (rounded.endsWith(".0")) rounded.dropLast(2) else rounded
    }

    /** 场次编号（总览逐场卡片）：01 代表当月最早一场（PRD FR-4.2 / 6.5）。 */
    fun eventNumber(indexFromOne: Int): String = indexFromOne.toString().padStart(2, '0')
}
