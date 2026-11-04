package com.cocwar.next.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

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
 * 应用主题。
 *
 * [darkTheme] 由外层（设置页偏好）决定；缺省跟随系统。
 * 本阶段只提供 Material 3 的基础色板，后续多主题扩展时在此按风格 ID 分支。
 */
@Composable
fun CocWarToolTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme,
        typography = CocWarToolTypography,
        content = content,
    )
}
