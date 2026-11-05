package com.cocwar.next.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/*
 * 原始色板（UI-DESIGN-SPEC 2.2，Paper-like Minimalism）。
 * 这里是唯一允许出现十六进制色值的地方；页面与组件只能通过 MaterialTheme.colorScheme
 * 或 LocalCocWarColors 取值，禁止重复硬编码。
 */

private object LightPalette {
    val background = Color(0xFFF7F6F1)
    val surface = Color(0xFFFFFFFF)
    val surfaceSecondary = Color(0xFFF0EFE8)
    val primary = Color(0xFF315C49)
    val primaryContainer = Color(0xFFE3ECE5)
    val primaryDark = Color(0xFF234536)
    val textPrimary = Color(0xFF252A26)
    val textSecondary = Color(0xFF66705F)
    val textTertiary = Color(0xFF9A9E96)
    val border = Color(0xFFE7E6DE)
    val success = Color(0xFF43845D)
    val warning = Color(0xFFB77A32)
    val error = Color(0xFFB94B45)
    val info = Color(0xFF527C9A)

    val successContainer = Color(0xFFE4EFE7)
    val warningContainer = Color(0xFFF6EBDD)
    val errorContainer = Color(0xFFF7E5E3)
    val infoContainer = Color(0xFFE4EDF3)
    val onSuccessContainer = Color(0xFF1F3D2B)
    val onWarningContainer = Color(0xFF4A2F12)
    val onErrorContainer = Color(0xFF5B211E)
    val onInfoContainer = Color(0xFF1F3444)
    val star = Color(0xFFB08239)
    val starEmpty = Color(0xFFCFCBBE)
}

private object DarkPalette {
    val background = Color(0xFF171C19)
    val surface = Color(0xFF202722)
    val surfaceSecondary = Color(0xFF29332C)
    val primary = Color(0xFF91B59C)
    val primaryContainer = Color(0xFF304638)
    val primaryDark = Color(0xFF6F957C)
    val textPrimary = Color(0xFFE8EDE8)
    val textSecondary = Color(0xFFA6B0A7)
    val textTertiary = Color(0xFF7C887E)
    val border = Color(0xFF354039)
    val success = Color(0xFF82B88F)
    val warning = Color(0xFFD6A565)
    val error = Color(0xFFE28A82)
    val info = Color(0xFF8EADC4)

    val successContainer = Color(0xFF2B4233)
    val warningContainer = Color(0xFF44341F)
    val errorContainer = Color(0xFF4C2421)
    val infoContainer = Color(0xFF273945)
    val onSuccessContainer = Color(0xFFCDE6D6)
    val onWarningContainer = Color(0xFFF2DFC2)
    val onErrorContainer = Color(0xFFF6D6D2)
    val onInfoContainer = Color(0xFFD7E5EF)
    val star = Color(0xFFD8B273)
    val starEmpty = Color(0xFF4A554D)
}

/**
 * 扩展语义色（UI-DESIGN-SPEC 2.2）。
 *
 * Material 3 的 ColorScheme 没有 success / warning / info / star / border 等语义槽，
 * 由本类型补齐，并通过 [LocalCocWarColors] 提供给组件，避免在组件里写死色值。
 */
@Immutable
data class CocWarColors(
    val surfaceSecondary: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val border: Color,
    val primaryDark: Color,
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
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        border = border,
        primaryDark = primaryDark,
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
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textTertiary = textTertiary,
        border = border,
        primaryDark = primaryDark,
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

/** Material 3 角色映射：现有业务页面只使用这些标准角色即可获得统一外观。 */
val LightCocWarColorScheme: ColorScheme = lightColorScheme(
    primary = LightPalette.primary,
    onPrimary = LightPalette.surface,
    primaryContainer = LightPalette.primaryContainer,
    onPrimaryContainer = LightPalette.primaryDark,
    secondary = Color(0xFF5B7265),
    onSecondary = LightPalette.surface,
    secondaryContainer = LightPalette.primaryContainer,
    onSecondaryContainer = LightPalette.textPrimary,
    tertiary = LightPalette.info,
    onTertiary = LightPalette.surface,
    tertiaryContainer = LightPalette.infoContainer,
    onTertiaryContainer = LightPalette.onInfoContainer,
    background = LightPalette.background,
    onBackground = LightPalette.textPrimary,
    surface = LightPalette.surface,
    onSurface = LightPalette.textPrimary,
    surfaceVariant = LightPalette.surfaceSecondary,
    onSurfaceVariant = LightPalette.textSecondary,
    // M3 的容器层级（底部导航 / 弹层 / 卡片）必须跟着纸感主题走，
    // 不定义就会退回 M3 默认紫色，整块 UI 跑出规范色板（spec 2.2）。
    surfaceContainerLowest = LightPalette.surface,
    surfaceContainerLow = LightPalette.background,
    surfaceContainer = LightPalette.surfaceSecondary,
    surfaceContainerHigh = LightPalette.surfaceSecondary,
    surfaceContainerHighest = LightPalette.surfaceSecondary,
    surfaceTint = LightPalette.primary,
    outline = LightPalette.border,
    outlineVariant = Color(0xFFEFEEE8),
    error = LightPalette.error,
    onError = LightPalette.surface,
    errorContainer = LightPalette.errorContainer,
    onErrorContainer = LightPalette.onErrorContainer,
    inverseSurface = LightPalette.textPrimary,
    inverseOnSurface = LightPalette.surface,
    inversePrimary = DarkPalette.primary,
    scrim = Color.Black,
)

val DarkCocWarColorScheme: ColorScheme = darkColorScheme(
    primary = DarkPalette.primary,
    onPrimary = DarkPalette.background,
    primaryContainer = DarkPalette.primaryContainer,
    onPrimaryContainer = DarkPalette.onSuccessContainer,
    secondary = DarkPalette.textSecondary,
    onSecondary = DarkPalette.background,
    secondaryContainer = DarkPalette.border,
    onSecondaryContainer = DarkPalette.textPrimary,
    tertiary = DarkPalette.info,
    onTertiary = DarkPalette.background,
    tertiaryContainer = DarkPalette.infoContainer,
    onTertiaryContainer = DarkPalette.onInfoContainer,
    background = DarkPalette.background,
    onBackground = DarkPalette.textPrimary,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.textPrimary,
    surfaceVariant = DarkPalette.surfaceSecondary,
    onSurfaceVariant = DarkPalette.textSecondary,
    surfaceContainerLowest = DarkPalette.background,
    surfaceContainerLow = DarkPalette.surface,
    surfaceContainer = DarkPalette.surface,
    surfaceContainerHigh = DarkPalette.surfaceSecondary,
    surfaceContainerHighest = DarkPalette.surfaceSecondary,
    surfaceTint = DarkPalette.primary,
    outline = DarkPalette.border,
    outlineVariant = Color(0xFF2C352F),
    error = DarkPalette.error,
    onError = DarkPalette.background,
    errorContainer = DarkPalette.errorContainer,
    onErrorContainer = DarkPalette.onErrorContainer,
    inverseSurface = DarkPalette.textPrimary,
    inverseOnSurface = DarkPalette.background,
    inversePrimary = LightPalette.primary,
    scrim = Color.Black,
)

val LocalCocWarColors = staticCompositionLocalOf { LightCocWarColors }
