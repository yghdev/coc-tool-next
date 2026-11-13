package com.cocwar.next.domain.capture

/**
 * 「这一屏到底动没动」的判定（PRD FR-11.2 滚动截屏的停止条件）。
 *
 * 为什么不用精确重叠检测：游戏列表的滚动位移不是采样步长的整数倍，
 * 行级签名无法像素级对齐（实测在部落冲突「我方战队」列表上重叠恒为 null），
 * 一旦把它当停止条件，就会「截一张就停」。
 *
 * 本类只看**粗网格灰度差异**：只要有足够比例的网格点变了，就认为列表还在滚；
 * 几乎没变说明已经到底（或该页根本不可滚动），可以停。
 * 纯计算、不碰 Android，可 100% JVM 单测。
 */
object FrameDiff {

    /** 单个网格点的灰度容差：抗 JPEG 压缩噪点与轻微渲染抖动。 */
    const val PIXEL_TOLERANCE: Int = 8

    /** 变化网格点占比低于该值时，认为两帧是同一屏。 */
    const val SAME_FRAME_MAX_CHANGED_RATIO: Float = 0.02f

    /**
     * 两帧的变化网格点占比（0..1）。
     *
     * @param previous 上一帧的粗网格灰度（行 × 列）
     * @param next 当前帧的粗网格灰度（行 × 列）
     * @return 变化点占比；尺寸不一致时返回 1（视为「变了」，宁可多截一张也不漏）
     */
    fun changedRatio(previous: List<IntArray>, next: List<IntArray>): Float {
        if (previous.isEmpty() || next.isEmpty()) return 1f
        if (previous.size != next.size) return 1f
        var total = 0
        var changed = 0
        for (row in previous.indices) {
            val a = previous[row]
            val b = next[row]
            if (a.size != b.size) return 1f
            for (col in a.indices) {
                total++
                if (kotlin.math.abs(a[col] - b[col]) > PIXEL_TOLERANCE) changed++
            }
        }
        if (total == 0) return 1f
        return changed.toFloat() / total
    }

    /**
     * 两帧是否「没动」（已到底或不可滚动）。
     *
     * @param maxChangedRatio 允许的最大变化占比，默认 [SAME_FRAME_MAX_CHANGED_RATIO]
     */
    fun isSameFrame(
        previous: List<IntArray>,
        next: List<IntArray>,
        maxChangedRatio: Float = SAME_FRAME_MAX_CHANGED_RATIO,
    ): Boolean = changedRatio(previous, next) <= maxChangedRatio
}
