package com.cocwar.next.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * 原始色板（UI-DESIGN-SPEC v3.0，Warm Sand / Ink Jade）。
 *
 * 这里是唯一允许出现十六进制色值的地方；页面与组件只能通过 MaterialTheme.colorScheme
 * 或 LocalCocWarColors 取值，禁止重复硬编码。
 *
 * 设计取向（v3.0 换掉 v2.0 的冷灰 + 通用蓝）：
 * - 页面底 = 暖砂纸色（低饱和暖灰，不是纯白，减少蓝光与后台感），内容承载 = 纯白卡；
 * - 主色 = 墨色（filled 主操作），唯一强调色 = 墨玉（选中/链接/进度）；
 * - 层级靠「白卡 + 1px 可见 border + 间距」，不靠阴影和色调堆叠。
 *
 * 全部文字/语义色对比度均已按 WCAG 2.x 实算并通过 DesignTokenTest：
 * - 正文（textPrimary/textSecondary/textTertiary）在三层底（background / surface /
 *   surfaceSecondary）上均 ≥ 4.5:1；
 * - 白卡片与页面底的面差 1.111:1（≥ 1.1，肉眼可感知分组）。
 */

private object LightPalette {
    /** 页面底：暖砂纸色，与纯白卡面差 1.111:1。 */
    val background = Color(0xFFF4F3EE)

    /** 内容承载：纯白卡片 / 列表。 */
    val surface = Color(0xFFFFFFFF)

    /** 次级面：内嵌输入、标签底、图表底（暖灰）。 */
    val surfaceSecondary = Color(0xFFEEECE6)

    /** 浮层（Dialog / Sheet / Menu）用白 + 阴影，不用色调差。 */
    val surfaceElevated = Color(0xFFFFFFFF)

    /** 主色 = 墨色（filled 主操作）。 */
    val primary = Color(0xFF1A1C19)
    val primaryContainer = Color(0xFFE7E6DF)
    val primaryDark = Color(0xFF0B0D0B)

    val textPrimary = Color(0xFF1A1C19)
    val textSecondary = Color(0xFF5A615B)
    val textTertiary = Color(0xFF666D67)
    val border = Color(0xFFDEDCD2)

    /** 唯一强调色：深墨玉（选中态 / 链接 / 进度）。 */
    val accent = Color(0xFF0E6B5B)
    val accentContainer = Color(0xFFDFF0EA)
    val onAccentContainer = Color(0xFF0B5145)

    val success = Color(0xFF067647)
    val warning = Color(0xFFB54708)
    val error = Color(0xFFB42318)
    val info = Color(0xFF175CD3)

    val successContainer = Color(0xFFE7F6EC)
    val warningContainer = Color(0xFFFDF3E7)
    val errorContainer = Color(0xFFFDECEA)
    val infoContainer = Color(0xFFEAF2FE)
    val onSuccessContainer = Color(0xFF05603A)
    val onWarningContainer = Color(0xFF93370D)
    val onErrorContainer = Color(0xFF912018)
    val onInfoContainer = Color(0xFF194185)

    /** 星数：琥珀色只在图形层使用（对白 3.64:1，满足非正文 3:1）。 */
    val star = Color(0xFFB7791F)
    val starEmpty = Color(0xFFD9DDE3)
}

private object DarkPalette {
    /** 页面底：暖黑，与卡片面差 1.102:1。 */
    val background = Color(0xFF0D100E)
    val surface = Color(0xFF181C19)
    val surfaceSecondary = Color(0xFF222823)
    val surfaceElevated = Color(0xFF1B201C)

    /** 深色下主色反相为近白（白底黑字 ↔ 黑底白字），与浅色对称。 */
    val primary = Color(0xFFE8EAE4)
    val primaryContainer = Color(0xFF252B26)
    val primaryDark = Color(0xFFFFFFFF)

    val textPrimary = Color(0xFFE8EAE4)
    val textSecondary = Color(0xFFA5ADA6)
    val textTertiary = Color(0xFF939B94)
    val border = Color(0xFF39413B)

    val accent = Color(0xFF6FD6C0)
    val accentContainer = Color(0xFF12332C)
    val onAccentContainer = Color(0xFFA5E8D9)

    val success = Color(0xFF75E0A7)
    val warning = Color(0xFFFEC84B)
    val error = Color(0xFFFDA29B)
    val info = Color(0xFF84CAFF)

    val successContainer = Color(0xFF0F2A1D)
    val warningContainer = Color(0xFF2B2210)
    val errorContainer = Color(0xFF2E1613)
    val infoContainer = Color(0xFF0D2438)
    val onSuccessContainer = Color(0xFF75E0A7)
    val onWarningContainer = Color(0xFFFEC84B)
    val onErrorContainer = Color(0xFFFDA29B)
    val onInfoContainer = Color(0xFF84CAFF)

    val star = Color(0xFFF5B850)
    val starEmpty = Color(0xFF3A4048)
}

/**
 * 扩展语义色（UI-DESIGN-SPEC v2.0 §2.2）。
 *
 * Material 3 的 ColorScheme 没有 success / warning / info / star / border / accent 等语义槽，
 * 由本类型补齐，并通过 [LocalCocWarColors] 提供给组件，避免在组件里写死色值。
 */
@Immutable
data class CocWarColors(
    val surfaceSecondary: Color,
    /** 浮层底色：浅色为白 + 阴影，深色为一档抬升的中性面。 */
    val surfaceElevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val border: Color,
    val primaryDark: Color,
    /** 唯一强调色：选中态、链接、进度、焦点。 */
    val accent: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val success: Color,
    val onSuccessContainer: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarningContainer: Color,
    val warningContainer: Color,
    val error: Color,
    val onErrorContainer: Color,
    val errorContainer: Color,
    val info: Color,
    val onInfoContainer: Color,
    val infoContainer: Color,
    val star: Color,
    val starEmpty: Color,
)

val LightCocWarColors: CocWarColors = with(LightPalette) {
    CocWarColors(
        surfaceSecondary = surfaceSecondary,
        surfaceElevated = surfaceElevated,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        border = border,
        primaryDark = primaryDark,
        accent = accent,
        accentContainer = accentContainer,
        onAccentContainer = onAccentContainer,
        success = success,
        onSuccessContainer = onSuccessContainer,
        successContainer = successContainer,
        warning = warning,
        onWarningContainer = onWarningContainer,
        warningContainer = warningContainer,
        error = error,
        onErrorContainer = onErrorContainer,
        errorContainer = errorContainer,
        info = info,
        onInfoContainer = onInfoContainer,
        infoContainer = infoContainer,
        star = star,
        starEmpty = starEmpty,
    )
}

val DarkCocWarColors: CocWarColors = with(DarkPalette) {
    CocWarColors(
        surfaceSecondary = surfaceSecondary,
        surfaceElevated = surfaceElevated,
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        border = border,
        primaryDark = primaryDark,
        accent = accent,
        accentContainer = accentContainer,
        onAccentContainer = onAccentContainer,
        success = success,
        onSuccessContainer = onSuccessContainer,
        successContainer = successContainer,
        warning = warning,
        onWarningContainer = onWarningContainer,
        warningContainer = warningContainer,
        error = error,
        onErrorContainer = onErrorContainer,
        errorContainer = errorContainer,
        info = info,
        onInfoContainer = onInfoContainer,
        infoContainer = infoContainer,
        star = star,
        starEmpty = starEmpty,
    )
}

/** Material 3 角色映射：业务页面只使用这些标准角色即可获得统一外观。 */
val LightCocWarColorScheme: ColorScheme = lightColorScheme(
    primary = LightPalette.primary,
    onPrimary = LightPalette.surface,
    primaryContainer = LightPalette.primaryContainer,
    onPrimaryContainer = LightPalette.textPrimary,
    secondary = LightPalette.accent,
    onSecondary = LightPalette.surface,
    secondaryContainer = LightPalette.accentContainer,
    onSecondaryContainer = LightPalette.onAccentContainer,
    tertiary = LightPalette.warning,
    onTertiary = LightPalette.surface,
    tertiaryContainer = LightPalette.warningContainer,
    onTertiaryContainer = LightPalette.onWarningContainer,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceSecondary,
    onSurfaceVariant = LightPalette.textSecondary,
    // 五档容器：浅色浮层统一用「白 + 阴影」，档位只保证 M3 组件不回落到默认紫。
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAF9F5),
    surfaceContainer = Color(0xFFF7F6F1),
    surfaceContainerHigh = LightPalette.surfaceElevated,
    surfaceContainerHighest = LightPalette.surfaceElevated,
    surfaceTint = Color(0xFFFFFFFF),
    outline = LightPalette.border,
    outlineVariant = LightPalette.border,
    error = LightPalette.error,
    onError = LightPalette.surface,
    errorContainer = LightPalette.errorContainer,
    onErrorContainer = LightPalette.onErrorContainer,
    inverseSurface = LightPalette.textPrimary,
    inverseOnSurface = LightPalette.surface,
    inversePrimary = DarkPalette.primary,
    scrim = Color(0xFF000000),
)

val DarkCocWarColorScheme: ColorScheme = darkColorScheme(
    primary = DarkPalette.primary,
    onPrimary = DarkPalette.background,
    primaryContainer = DarkPalette.primaryContainer,
    onPrimaryContainer = DarkPalette.textPrimary,
    secondary = DarkPalette.accent,
    onSecondary = Color(0xFF06182E),
    secondaryContainer = DarkPalette.accentContainer,
    onSecondaryContainer = DarkPalette.onAccentContainer,
    tertiary = DarkPalette.warning,
    onTertiary = Color(0xFF2B2210),
    tertiaryContainer = DarkPalette.warningContainer,
    onTertiaryContainer = DarkPalette.onWarningContainer,
    background = DarkPalette.background,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceSecondary,
    onSurfaceVariant = DarkPalette.textSecondary,
    // 深色阴影不可见，浮层层级改由五档中性面表达（每档 ≥1.05 面差）。
    surfaceContainerLowest = DarkPalette.background,
    surfaceContainerLow = Color(0xFF121512),
    surfaceContainer = Color(0xFF171A17),
    surfaceContainerHigh = DarkPalette.surfaceElevated,
    surfaceContainerHighest = DarkPalette.primaryContainer,
    surfaceTint = DarkPalette.surface,
    outline = DarkPalette.border,
    outlineVariant = DarkPalette.border,
    error = DarkPalette.error,
    onError = DarkPalette.errorContainer,
    errorContainer = DarkPalette.errorContainer,
    onErrorContainer = DarkPalette.onErrorContainer,
    inverseSurface = DarkPalette.textPrimary,
    inverseOnSurface = DarkPalette.background,
    inversePrimary = LightPalette.primary,
    scrim = Color(0xFF000000),
)

val LocalCocWarColors = staticCompositionLocalOf { LightCocWarColors }
