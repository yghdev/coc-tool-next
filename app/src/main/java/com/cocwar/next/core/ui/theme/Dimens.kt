package com.cocwar.next.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 间距与尺寸 Token（UI-DESIGN-SPEC 4 / 10.1）。
 *
 * 采用 4dp 基础栅格；所有页面/组件通过 [LocalSpacing] / [LocalCocWarSizes] 取值，
 * 不写 `padding(13.dp)` 这类魔法数字。
 */
@Immutable
data class CocWarSpacing(
    val x1: Dp = 4.dp,
    val x2: Dp = 8.dp,
    val x3: Dp = 12.dp,
    val x4: Dp = 16.dp,
    val x5: Dp = 20.dp,
    val x6: Dp = 24.dp,
    val x7: Dp = 32.dp,
    val x8: Dp = 40.dp,
)

@Immutable
data class CocWarSizes(
    /** 最小触控区域（spec 10.1）。 */
    val minTouchTarget: Dp = 48.dp,
    /** 标准按钮高度。 */
    val buttonHeight: Dp = 48.dp,
    /** 底部导航内容区高度（不含系统手势区 insets）：22dp 图标 + 11sp 标签 + 底部留白。 */
    val bottomBarHeight: Dp = 60.dp,
    /** 顶部标题栏高度（M3 默认 64dp；收紧到 56dp，减少首屏顶部留白）。 */
    val topBarHeight: Dp = 56.dp,
    /** 底部导航图标尺寸（比正文图标略小，给标签留空间）。 */
    val navIconSize: Dp = 22.dp,
    /** 列表行高度：单行 56 / 双行 72（spec 4.4）。 */
    val rowSingleLine: Dp = 56.dp,
    val rowTwoLine: Dp = 72.dp,
    /** 导航/主要图标。 */
    val iconLarge: Dp = 24.dp,
    /** 普通操作图标。 */
    val iconMedium: Dp = 20.dp,
    /** 辅助图标。 */
    val iconSmall: Dp = 16.dp,
    /** 星数图标。 */
    val starSize: Dp = 18.dp,
    /** 密集表格里的星数图标（成员表一行要放下 6 颗星）。 */
    val starSizeCompact: Dp = 12.dp,
    /** 空/错误状态图标容器。 */
    val stateIconSize: Dp = 56.dp,
    /** 状态标签高度（只读展示型 StatusChip）。 */
    val chipHeight: Dp = 26.dp,
    /** 可选 Chip 的视觉高度（触控仍保持 48dp，视觉更轻）。 */
    val chipVisualHeight: Dp = 36.dp,
    /** 可选 Chip 上下视觉内缩：(48 - 36) / 2。 */
    val chipVerticalInset: Dp = 6.dp,
    /** 顶栏动作的视觉尺寸（触控由 IconButton 扩到 48dp）。 */
    val appBarActionSize: Dp = 44.dp,
    /** 设置行/列表行的图标容器。 */
    val iconContainerSize: Dp = 28.dp,
    /** 底栏选中指示 pill 尺寸。 */
    val navIndicatorWidth: Dp = 44.dp,
    val navIndicatorHeight: Dp = 26.dp,
    /** 行尾 chevron 图标。 */
    val chevronSize: Dp = 18.dp,
    /** 详情成员行：进攻轮次标签列宽（第一次进攻 / 第二次进攻）。 */
    val attackLabelWidth: Dp = 72.dp,
    /** 详情成员行：摧毁率数字列宽。 */
    val attackPercentWidth: Dp = 48.dp,
    /** 按钮内加载指示器尺寸。 */
    val buttonProgressSize: Dp = 18.dp,
    /** 按钮内加载指示器线宽。 */
    val buttonProgressStroke: Dp = 2.dp,
    /** 描边宽度（次级按钮 / 分割线）。 */
    val borderWidth: Dp = 1.dp,
    /** 空心星轮廓线宽。 */
    val starStrokeWidth: Dp = 1.dp,
)

val CocWarSpacingDefault = CocWarSpacing()
val CocWarSizesDefault = CocWarSizes()

val LocalSpacing = staticCompositionLocalOf { CocWarSpacingDefault }
val LocalCocWarSizes = staticCompositionLocalOf { CocWarSizesDefault }

/**
 * 页面左右边距（spec 4.1）：手机默认 16dp；宽度 ≥600dp 时可增加到 20dp；
 * 平板级宽度（≥840dp）用 24dp。页面统一调用本函数，不各自写死。
 */
fun pageHorizontalPadding(screenWidthDp: Int): Dp = when {
    screenWidthDp >= 840 -> 24.dp
    screenWidthDp >= 600 -> 20.dp
    else -> 16.dp
}
