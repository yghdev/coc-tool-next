package com.cocwar.next.core.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * 动效 Token（UI-DESIGN-SPEC v2.6 §10.6）。
 *
 * 设计立场：不加很多动画，而是给每个切换一个短促、有层级暗示的转场——
 * 一级 tab 近瞬时、二级页 1/8 屏宽滑入、返回跟手（predictive back）。
 * 时长与缓动参照 Material 3 Expressive（2025）与 iOS HIG 的共识：
 * - 时长分级：press 100 / state 160 / fast 150 / tab 120 / page 280 / large 400；
 * - 页面转场的进入与退出永远使用不同缓动曲线（Decelerate vs Accelerate），禁线性。
 *
 * 本文件是动效时长 / 缓动 / 转场规格的唯一合法定义处；
 * feature 层禁止裸写 `tween(数字)`（`DesignTokenGuardTest` 锁定）。
 */
@Immutable
data class CocWarMotionTokens(
    /** 按压缩放：100ms（只表达手指按下，不改变布局）。 */
    val press: Int = 100,
    /** 按钮按下的缩放比例（0.98 = 轻微吸附感）。 */
    val pressScale: Float = 0.98f,
    /** 状态切换（chip / segmented 选中态）：160ms。 */
    val state: Int = 160,
    /** 快速反馈（选中态变色、小指示）：150ms。 */
    val fast: Int = 150,
    /** 页面转场：280ms。 */
    val page: Int = 280,
    /** 大容器（图库全屏、BottomSheet 级浮层）：400ms。 */
    val large: Int = 400,
    /** 一级 tab 之间切换：120ms 纯淡变（近瞬时，无位移）。 */
    val tab: Int = 120,
    /** 进入：快起缓落（M3 emphasized decelerate）。 */
    val enterEasing: CubicBezierEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f),
    /** 退出：慢起快走（M3 emphasized accelerate）。 */
    val exitEasing: CubicBezierEasing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f),
)

val CocWarMotionDefault = CocWarMotionTokens()

val LocalCocWarMotion = staticCompositionLocalOf { CocWarMotionDefault }

/** 二级页推入：新页从右侧滑入（初始偏移 1/8 屏宽）+ 淡入。 */
fun CocWarMotionTokens.pageEnter(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(durationMillis = page, easing = enterEasing),
        initialOffsetX = { it / 8 },
    ) + fadeIn(tween(durationMillis = page, easing = enterEasing))

/** 二级页被覆盖（前推）：向左少量滑出（1/16 屏宽）+ 淡出。 */
fun CocWarMotionTokens.pageExit(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(durationMillis = page, easing = exitEasing),
        targetOffsetX = { -it / 16 },
    ) + fadeOut(tween(durationMillis = page, easing = exitEasing))

/** 二级页返回（pop）：被揭示页从左侧少量滑入（1/16 屏宽）+ 淡入。 */
fun CocWarMotionTokens.pagePopEnter(): EnterTransition =
    slideInHorizontally(
        animationSpec = tween(durationMillis = page, easing = enterEasing),
        initialOffsetX = { -it / 16 },
    ) + fadeIn(tween(durationMillis = page, easing = enterEasing))

/** 二级页被退出（pop）：向右滑出（1/8 屏宽）+ 淡出。 */
fun CocWarMotionTokens.pagePopExit(): ExitTransition =
    slideOutHorizontally(
        animationSpec = tween(durationMillis = page, easing = exitEasing),
        targetOffsetX = { it / 8 },
    ) + fadeOut(tween(durationMillis = page, easing = exitEasing))

/** 一级 tab 进入：120ms 纯淡入（近瞬时，无位移）。 */
fun CocWarMotionTokens.tabEnter(): EnterTransition =
    fadeIn(tween(durationMillis = tab, easing = LinearEasing))

/** 一级 tab 退出：120ms 纯淡出。 */
fun CocWarMotionTokens.tabExit(): ExitTransition =
    fadeOut(tween(durationMillis = tab, easing = LinearEasing))
