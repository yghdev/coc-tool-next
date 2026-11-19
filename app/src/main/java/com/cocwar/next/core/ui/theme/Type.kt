package com.cocwar.next.core.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 统一版式（UI-DESIGN-SPEC 3.2）。
 *
 * 字号/字重/行高只在本文件定义；页面与组件不得再写死 `fontSize`/`lineHeight`。
 * 中文字形使用系统默认无衬线字体（不引入第三方字体依赖）。
 */
private val Sans = FontFamily.Default

val CocWarToolTypography: Typography = Typography(
    displayLarge = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = -0.6.sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = -0.4.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        letterSpacing = -0.3.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 26.sp,
        letterSpacing = -0.16.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = Sans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

/**
 * 数字排版（UI-DESIGN-SPEC 3.3）：等宽数字（Tabular Figures）。
 *
 * 统计数字必须用这些样式，保证星数、次数、百分比纵向对齐；
 * 不要在组件里自行 `fontSize = ...` 拼一套数字样式。
 */
object CocWarNumericStyles {

    /** 对应 Display：极少数关键总览数字。 */
    val display: TextStyle = CocWarToolTypography.displayLarge.copy(
        fontFeatureSettings = TABULAR_FIGURES,
    )

    /** 对应 Headline Large。 */
    val headline: TextStyle = CocWarToolTypography.headlineLarge.copy(
        fontFeatureSettings = TABULAR_FIGURES,
    )

    /** 对应 Title Large：卡片/统计项主数字。 */
    val title: TextStyle = CocWarToolTypography.titleLarge.copy(
        fontFeatureSettings = TABULAR_FIGURES,
    )

    /** 对应 Body Medium：正文中的数字。 */
    val body: TextStyle = CocWarToolTypography.bodyMedium.copy(
        fontFeatureSettings = TABULAR_FIGURES,
    )

    /** 对应 Label Large：按钮/标签中的数字。 */
    val label: TextStyle = CocWarToolTypography.labelLarge.copy(
        fontFeatureSettings = TABULAR_FIGURES,
    )
}

/** OpenType 等宽数字特性；放在 Token 层避免组件各自拼字符串。 */
const val TABULAR_FIGURES: String = "tnum"
