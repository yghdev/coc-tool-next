package com.cocwar.next.core.ui.format

import java.util.Locale

/**
 * 比率 / 百分数的展示换算（全 App 一份，避免统计页与成员详情各写一套精度）。
 *
 * 口径来源仍是 domain：这里只做 Double → 字符串，不参与任何计算。
 */
object PercentFormat {

    /** 比率 0..1 → "62.5%"。 */
    fun ratio(ratio: Double): String = String.format(Locale.ROOT, "%.1f%%", (ratio * 100).coerceIn(0.0, 100.0))
}
