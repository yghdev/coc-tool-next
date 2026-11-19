package com.cocwar.next.core.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.cocwar.next.core.datastore.ThemeMode

/**
 * 应用统一主题入口（UI-DESIGN-SPEC 14.1 / 11）。
 *
 * - 浅色、深色、跟随系统由 [ThemeMode] 决定；
 * - 所有颜色/字体/圆角/间距通过 MaterialTheme 或 CompositionLocal 提供；
 * - 业务页面不需要感知具体色值，只引用角色 Token。
 *
 * 既有业务入口 `CocWarToolTheme(themeMode = ...)` 签名保持不变，避免影响现有架构。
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
    CocWarToolTheme(darkTheme = darkTheme, content = content)
}

/**
 * 直接按明暗构建主题；供 Preview / 测试显式指定浅色或深色，不依赖设备设置。
 */
@Composable
fun CocWarToolTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalCocWarColors provides if (darkTheme) DarkCocWarColors else LightCocWarColors,
        LocalSpacing provides CocWarSpacingDefault,
        LocalCocWarShapes provides CocWarShapeTokensDefault,
        LocalCocWarSizes provides CocWarSizesDefault,
        LocalCocWarMotion provides CocWarMotionDefault,
    ) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkCocWarColorScheme else LightCocWarColorScheme,
            typography = CocWarToolTypography,
            shapes = CocWarMaterialShapes,
            content = content,
        )
    }
}

/** 组件的浅色/深色 Preview 统一走这里，保证预览与真机主题一致。 */
@Composable
fun CocWarPreviewTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit,
) {
    CocWarToolTheme(darkTheme = darkTheme, content = content)
}
