package com.cocwar.next.core.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设计 Token 的可读性回归（UI-DESIGN-SPEC 2.2 / 11 / 13）。
 *
 * 纯 JVM 测试，不依赖 Android 环境：直接对两套 `ColorScheme` 与扩展语义色计算
 * WCAG 2.x 对比度，防止改色时把正文/按钮/状态标签改到看不清。
 * 阈值：
 * - 正文类文字（onSurface / onSurfaceVariant / onPrimary / textSecondary）≥ 4.5（WCAG AA 正文）；
 * - 状态容器内的文字（onXxxContainer / xxxContainer）≥ 4.5；
 * - 状态色本身作为图形/大号强调色时对容器 ≥ 3.0（WCAG AA 非正文）；
 * - 浅色与深色的语义色必须不同，避免深色值被误用到浅色（或反之）。
 */
class DesignTokenTest {

    // ---- 浅色：正文与按钮 ---------------------------------------------------

    @Test
    fun `light onSurface on background meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = LightCocWarColorScheme.onSurface,
            background = LightCocWarColorScheme.background,
            minRatio = WCAG_AA_BODY,
            label = "light onSurface/background",
        )
    }

    @Test
    fun `light onSurfaceVariant on surface meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = LightCocWarColorScheme.onSurfaceVariant,
            background = LightCocWarColorScheme.surface,
            minRatio = WCAG_AA_BODY,
            label = "light onSurfaceVariant/surface",
        )
    }

    @Test
    fun `light onPrimary on primary meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = LightCocWarColorScheme.onPrimary,
            background = LightCocWarColorScheme.primary,
            minRatio = WCAG_AA_BODY,
            label = "light onPrimary/primary",
        )
    }

    @Test
    fun `light onSecondary on secondary meets WCAG AA 4_5`() {
        // v3.1 主按钮改用墨玉 secondary：浅色深玉底白字。
        assertContrastAtLeast(
            foreground = LightCocWarColorScheme.onSecondary,
            background = LightCocWarColorScheme.secondary,
            minRatio = WCAG_AA_BODY,
            label = "light onSecondary/secondary",
        )
    }

    @Test
    fun `light textSecondary on surfaceSecondary meets WCAG AA 4_5 with float tolerance`() {
        // #66705F on #F0EFE8 ≈ 4.50：WCAG AA 4.5，浮点容差 0.01。
        assertContrastAtLeast(
            foreground = LightCocWarColors.textSecondary,
            background = LightCocWarColors.surfaceSecondary,
            minRatio = WCAG_AA_BODY_WITH_TOLERANCE,
            label = "light textSecondary/surfaceSecondary",
        )
    }

    // ---- 深色：正文与按钮 ---------------------------------------------------

    @Test
    fun `dark onSurface on background meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = DarkCocWarColorScheme.onSurface,
            background = DarkCocWarColorScheme.background,
            minRatio = WCAG_AA_BODY,
            label = "dark onSurface/background",
        )
    }

    @Test
    fun `dark onSurfaceVariant on surface meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = DarkCocWarColorScheme.onSurfaceVariant,
            background = DarkCocWarColorScheme.surface,
            minRatio = WCAG_AA_BODY,
            label = "dark onSurfaceVariant/surface",
        )
    }

    @Test
    fun `dark onPrimary on primary meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = DarkCocWarColorScheme.onPrimary,
            background = DarkCocWarColorScheme.primary,
            minRatio = WCAG_AA_BODY,
            label = "dark onPrimary/primary",
        )
    }

    @Test
    fun `dark onSecondary on secondary meets WCAG AA 4_5`() {
        // v3.1 主按钮改用墨玉 secondary：深色浅玉底深字。
        assertContrastAtLeast(
            foreground = DarkCocWarColorScheme.onSecondary,
            background = DarkCocWarColorScheme.secondary,
            minRatio = WCAG_AA_BODY,
            label = "dark onSecondary/secondary",
        )
    }

    @Test
    fun `dark textSecondary on surfaceSecondary meets WCAG AA 4_5`() {
        assertContrastAtLeast(
            foreground = DarkCocWarColors.textSecondary,
            background = DarkCocWarColors.surfaceSecondary,
            minRatio = WCAG_AA_BODY,
            label = "dark textSecondary/surfaceSecondary",
        )
    }

    // ---- 状态容器内的文字（StatusChip 可读性） ------------------------------

    @Test
    fun `light status chip content on containers meets WCAG AA 4_5`() {
        assertStatusChipContainers(colors = LightCocWarColors, label = "light")
    }

    @Test
    fun `dark status chip content on containers meets WCAG AA 4_5`() {
        assertStatusChipContainers(colors = DarkCocWarColors, label = "dark")
    }

    // ---- 状态色作图形/强调色时对容器 ≥ 3.0 ---------------------------------

    @Test
    fun `light status accents on containers meet WCAG AA 3_0 for non-text`() {
        assertStatusAccents(colors = LightCocWarColors, label = "light")
    }

    @Test
    fun `dark status accents on containers meet WCAG AA 3_0 for non-text`() {
        assertStatusAccents(colors = DarkCocWarColors, label = "dark")
    }

    // ---- 浅色与深色语义色必须不同（避免误用） ------------------------------

    @Test
    fun `light and dark color scheme roles are all different`() {
        val pairs = listOf(
            "primary" to (LightCocWarColorScheme.primary to DarkCocWarColorScheme.primary),
            "onPrimary" to (LightCocWarColorScheme.onPrimary to DarkCocWarColorScheme.onPrimary),
            "primaryContainer" to
                (LightCocWarColorScheme.primaryContainer to DarkCocWarColorScheme.primaryContainer),
            "onPrimaryContainer" to
                (LightCocWarColorScheme.onPrimaryContainer to DarkCocWarColorScheme.onPrimaryContainer),
            "secondary" to (LightCocWarColorScheme.secondary to DarkCocWarColorScheme.secondary),
            "onSecondary" to (LightCocWarColorScheme.onSecondary to DarkCocWarColorScheme.onSecondary),
            "tertiary" to (LightCocWarColorScheme.tertiary to DarkCocWarColorScheme.tertiary),
            "onTertiary" to (LightCocWarColorScheme.onTertiary to DarkCocWarColorScheme.onTertiary),
            "background" to (LightCocWarColorScheme.background to DarkCocWarColorScheme.background),
            "onBackground" to (LightCocWarColorScheme.onBackground to DarkCocWarColorScheme.onBackground),
            "surface" to (LightCocWarColorScheme.surface to DarkCocWarColorScheme.surface),
            "onSurface" to (LightCocWarColorScheme.onSurface to DarkCocWarColorScheme.onSurface),
            "surfaceVariant" to (LightCocWarColorScheme.surfaceVariant to DarkCocWarColorScheme.surfaceVariant),
            "onSurfaceVariant" to
                (LightCocWarColorScheme.onSurfaceVariant to DarkCocWarColorScheme.onSurfaceVariant),
            "outline" to (LightCocWarColorScheme.outline to DarkCocWarColorScheme.outline),
            "outlineVariant" to
                (LightCocWarColorScheme.outlineVariant to DarkCocWarColorScheme.outlineVariant),
            "error" to (LightCocWarColorScheme.error to DarkCocWarColorScheme.error),
            "onError" to (LightCocWarColorScheme.onError to DarkCocWarColorScheme.onError),
            "errorContainer" to (LightCocWarColorScheme.errorContainer to DarkCocWarColorScheme.errorContainer),
            "onErrorContainer" to
                (LightCocWarColorScheme.onErrorContainer to DarkCocWarColorScheme.onErrorContainer),
        )
        pairs.forEach { (name, pair) ->
            assertNotEquals("ColorScheme.$name 浅色/深色不应相同（避免误用另一套值）", pair.first, pair.second)
        }
    }

    @Test
    fun `light and dark extended component colors are all different`() {
        val light = LightCocWarColors
        val dark = DarkCocWarColors
        val pairs = listOf(
            "surfaceSecondary" to (light.surfaceSecondary to dark.surfaceSecondary),
            "textPrimary" to (light.textPrimary to dark.textPrimary),
            "textSecondary" to (light.textSecondary to dark.textSecondary),
            "textTertiary" to (light.textTertiary to dark.textTertiary),
            "border" to (light.border to dark.border),
            "primaryDark" to (light.primaryDark to dark.primaryDark),
            "success" to (light.success to dark.success),
            "successContainer" to (light.successContainer to dark.successContainer),
            "onSuccessContainer" to (light.onSuccessContainer to dark.onSuccessContainer),
            "warning" to (light.warning to dark.warning),
            "warningContainer" to (light.warningContainer to dark.warningContainer),
            "onWarningContainer" to (light.onWarningContainer to dark.onWarningContainer),
            "error" to (light.error to dark.error),
            "errorContainer" to (light.errorContainer to dark.errorContainer),
            "onErrorContainer" to (light.onErrorContainer to dark.onErrorContainer),
            "info" to (light.info to dark.info),
            "infoContainer" to (light.infoContainer to dark.infoContainer),
            "onInfoContainer" to (light.onInfoContainer to dark.onInfoContainer),
            "star" to (light.star to dark.star),
            "starEmpty" to (light.starEmpty to dark.starEmpty),
        )
        pairs.forEach { (name, pair) ->
            assertNotEquals("CocWarColors.$name 浅色/深色不应相同", pair.first, pair.second)
        }
    }

    // ---- v2.0 中性白主题新增门槛（UI-DESIGN-SPEC v2.0 §2.2 / §11） ----------

    @Test
    fun `light tertiary text stays readable on all three surfaces`() {
        // 第三档灰只用于辅助信息，但仍是 12sp 正文级字号，必须 ≥ 4.5:1。
        listOf(
            LightCocWarColorScheme.background to "background",
            LightCocWarColorScheme.surface to "surface",
            LightCocWarColors.surfaceSecondary to "surfaceSecondary",
        ).forEach { (background, name) ->
            assertContrastAtLeast(
                foreground = LightCocWarColors.textTertiary,
                background = background,
                minRatio = WCAG_AA_BODY,
                label = "light textTertiary/$name",
            )
        }
    }

    @Test
    fun `dark tertiary text stays readable on all three surfaces`() {
        listOf(
            DarkCocWarColorScheme.background to "background",
            DarkCocWarColorScheme.surface to "surface",
            DarkCocWarColors.surfaceSecondary to "surfaceSecondary",
        ).forEach { (background, name) ->
            assertContrastAtLeast(
                foreground = DarkCocWarColors.textTertiary,
                background = background,
                minRatio = WCAG_AA_BODY,
                label = "dark textTertiary/$name",
            )
        }
    }

    @Test
    fun `light accent stays readable as text on cards`() {
        assertContrastAtLeast(
            foreground = LightCocWarColors.accent,
            background = LightCocWarColorScheme.surface,
            minRatio = WCAG_AA_BODY,
            label = "light accent/surface（链接、选中态文字）",
        )
    }

    @Test
    fun `dark accent stays readable as text on cards`() {
        assertContrastAtLeast(
            foreground = DarkCocWarColors.accent,
            background = DarkCocWarColorScheme.surface,
            minRatio = WCAG_AA_BODY,
            label = "dark accent/surface",
        )
    }

    @Test
    fun `star figure is visible against card surface in both themes`() {
        // 星数是图形而非正文，按 WCAG 非正文 3.0 判定。
        assertContrastAtLeast(
            foreground = LightCocWarColors.star,
            background = LightCocWarColorScheme.surface,
            minRatio = WCAG_AA_NON_TEXT,
            label = "light star/surface",
        )
        assertContrastAtLeast(
            foreground = DarkCocWarColors.star,
            background = DarkCocWarColorScheme.surface,
            minRatio = WCAG_AA_NON_TEXT,
            label = "dark star/surface",
        )
    }

    @Test
    fun `card surface separates from page background in both themes`() {
        // 面差 < 1.1 时用户看不出「白卡」与「页面底」的分组（v2.0 分组规则）。
        val light = contrastRatio(LightCocWarColorScheme.surface, LightCocWarColorScheme.background)
        val dark = contrastRatio(DarkCocWarColorScheme.surface, DarkCocWarColorScheme.background)
        assertTrue("浅色 surface/background 面差 %.3f < 1.10".format(light), light >= 1.10)
        assertTrue("深色 surface/background 面差 %.3f < 1.10".format(dark), dark >= 1.10)
    }

    @Test
    fun `inset container separates from card surface in both themes`() {
        val light = contrastRatio(
            LightCocWarColors.surfaceSecondary,
            LightCocWarColorScheme.surface,
        )
        val dark = contrastRatio(
            DarkCocWarColors.surfaceSecondary,
            DarkCocWarColorScheme.surface,
        )
        assertTrue("浅色 surfaceSecondary/surface 面差 %.3f < 1.03".format(light), light >= 1.03)
        assertTrue("深色 surfaceSecondary/surface 面差 %.3f < 1.03".format(dark), dark >= 1.03)
    }

    // ---- 私有工具：WCAG 相对亮度 / 对比度 -----------------------------------

    private fun assertContrastAtLeast(
        foreground: Color,
        background: Color,
        minRatio: Double,
        label: String,
    ) {
        val ratio = contrastRatio(foreground, background)
        assertTrue(
            "$label 对比度 %.2f < 要求 %.2f".format(ratio, minRatio),
            ratio >= minRatio,
        )
    }

    private fun assertStatusChipContainers(colors: CocWarColors, label: String) {
        assertContrastAtLeast(
            colors.onSuccessContainer,
            colors.successContainer,
            WCAG_AA_BODY,
            "$label onSuccessContainer/successContainer",
        )
        assertContrastAtLeast(
            colors.onWarningContainer,
            colors.warningContainer,
            WCAG_AA_BODY,
            "$label onWarningContainer/warningContainer",
        )
        assertContrastAtLeast(
            colors.onErrorContainer,
            colors.errorContainer,
            WCAG_AA_BODY,
            "$label onErrorContainer/errorContainer",
        )
        assertContrastAtLeast(
            colors.onInfoContainer,
            colors.infoContainer,
            WCAG_AA_BODY,
            "$label onInfoContainer/infoContainer",
        )
    }

    private fun assertStatusAccents(colors: CocWarColors, label: String) {
        assertContrastAtLeast(
            colors.success,
            colors.successContainer,
            WCAG_AA_NON_TEXT,
            "$label success/successContainer（非正文 3.0 目标）",
        )
        assertContrastAtLeast(
            colors.error,
            colors.errorContainer,
            WCAG_AA_NON_TEXT,
            "$label error/errorContainer（非正文 3.0 目标）",
        )
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val lighter = max(relativeLuminance(foreground), relativeLuminance(background))
        val darker = min(relativeLuminance(foreground), relativeLuminance(background))
        return (lighter + 0.05) / (darker + 0.05)
    }

    /** WCAG 2.x 相对亮度：sRGB 分量先线性化，再加权求和。 */
    private fun relativeLuminance(color: Color): Double {
        val red = linearize(color.red)
        val green = linearize(color.green)
        val blue = linearize(color.blue)
        return 0.2126 * red + 0.7152 * green + 0.0722 * blue
    }

    private fun linearize(channel: Float): Double {
        val value = channel.toDouble()
        return if (value <= 0.03928) {
            value / 12.92
        } else {
            ((value + 0.055) / 1.055).pow(2.4)
        }
    }

    private companion object {
        /** WCAG AA 正文目标。 */
        const val WCAG_AA_BODY = 4.5

        /** 正文目标 + 0.01 浮点容差（4.50 恰好达标的色对）。 */
        const val WCAG_AA_BODY_WITH_TOLERANCE = 4.49

        /** WCAG AA 非正文（图形/大号强调）目标。 */
        const val WCAG_AA_NON_TEXT = 3.0
    }
}
