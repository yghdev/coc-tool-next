package com.cocwar.next.core.platform.capture

import kotlin.math.roundToInt

/**
 * 滚动步长规划（用户设想：先认出列表区域，再算「该滑多少」）。
 *
 * 思路：列表是屏幕上一个纵向可滚动区域，高度为 H。想保证相邻两张有 20%~30% 重叠，
 * 每屏就滑 `H × 0.75`；这比「凭手感定一个屏幕比例」稳定得多，因为列表区通常比整屏小。
 *
 * 现实约束：游戏的滚动不是像素级可控（拖动距离 ≠ 滚动距离，还受惯性影响），
 * 所以规划出的步长只是**起点**，必须配合「每次截完测一次重叠」做闭环校正（见 [correct]）。
 * 本类只做纯计算，位图探测与手势在 Android 侧。
 */
object ScrollWindowPlanner {

    /** 目标重叠比例：列表高度的 45%（宁可多截两屏，也不要滑过头丢一行）。 */
    const val TARGET_OVERLAP_RATIO = 0.45f

    /** 单次滑动占列表高度的比例。 */
    const val SCROLL_RATIO = 1.0 - TARGET_OVERLAP_RATIO

    /** 重叠低于这个比例说明滑过头了，下一屏要少滑。 */
    private const val MIN_SAFE_OVERLAP_RATIO = 0.08f

    /** 重叠高于这个比例说明几乎没动，下一屏要多滑。 */
    private const val MAX_USELESS_OVERLAP_RATIO = 0.60f

    /** 步长调节幅度（每次 ±15%，避免来回震荡）。 */
    private const val ADJUST_STEP = 0.15f

    /**
     * 首屏之后每屏滑多少像素。
     *
     * @param listHeightPx 探测到的列表区高度；探测失败传屏幕高度
     */
    fun scrollDistancePx(listHeightPx: Int): Int {
        require(listHeightPx > 0) { "列表高度必须为正：$listHeightPx" }
        return (listHeightPx * SCROLL_RATIO).roundToInt()
    }

    /**
     * 根据实测重叠比例校正下一次的滑动比例（闭环）。
     *
     * @param currentRatio 本次用的比例（相对列表高度）
     * @param overlapRatio 实测重叠占列表高度的比例（0..1）；未知传 null
     * @return 下一次使用的比例，仍限制在 0.2..0.9
     */
    fun correct(currentRatio: Float, overlapRatio: Float?): Float {
        if (overlapRatio == null) return currentRatio.coerceIn(MIN_RATIO, MAX_RATIO)
        val next = when {
            overlapRatio < MIN_SAFE_OVERLAP_RATIO -> currentRatio * (1f - ADJUST_STEP)
            overlapRatio > MAX_USELESS_OVERLAP_RATIO -> currentRatio * (1f + ADJUST_STEP)
            else -> currentRatio
        }
        return next.coerceIn(MIN_RATIO, MAX_RATIO)
    }

    private const val MIN_RATIO = 0.2f
    private const val MAX_RATIO = 0.9f
}
