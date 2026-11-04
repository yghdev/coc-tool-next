package com.cocwar.next.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import com.cocwar.next.core.datastore.ThemeMode

private val LightColorScheme = lightColorScheme(
    primary = LedgerGreen40,
    onPrimary = LightSurface,
    secondary = Brass40,
    onSecondary = LightSurface,
    tertiary = Slate40,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
)

private val DarkColorScheme = darkColorScheme(
    primary = LedgerGreen80,
    onPrimary = DarkBackground,
    secondary = Brass80,
    onSecondary = DarkBackground,
    tertiary = Slate80,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
)

/**
 * 应用主题（Material 3 基础色板 + 统一版式）。
 *
 * 明暗由设置页的 [ThemeMode] 决定：
 * - [ThemeMode.SYSTEM] 跟随系统（默认，冷启动首选值）；
 * - [ThemeMode.LIGHT] / [ThemeMode.DARK] 由用户强制。
 *
 * 屏幕里只允许引用 `MaterialTheme.colorScheme` / `MaterialTheme.typography`，不写死颜色与字号。
 * 多风格色板（PRD FR-10.1，M6）后续在此按稳定风格 ID 分支。
 */
@Composable
fun CocWarToolTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = CocWarToolTypography,
        content = content,
    )
}
