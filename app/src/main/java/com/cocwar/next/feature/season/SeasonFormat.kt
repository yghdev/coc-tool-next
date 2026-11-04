package com.cocwar.next.feature.season

import java.util.Locale

/**
 * 赛季页纯格式化工具（不涉及业务口径，只把 use case 输出的比率转成界面文案）。
 *
 * 比率一律是 0..1 的 Double；use case 已保证零分母为 0，界面不会出现 NaN。
 * 百分比保留一位小数并使用 [Locale.ROOT]，避免小数点随设备语言变化。
 */
internal object SeasonFormat {

    /** 0..1 比率 → `"70.8%"`。 */
    fun formatRatio(ratio: Double): String =
        String.format(Locale.ROOT, "%.1f%%", (ratio * 100).coerceIn(0.0, 100.0))
}
