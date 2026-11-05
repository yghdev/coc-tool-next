package com.cocwar.next.domain.capture

/**
 * 滚动截屏的行级重叠检测（PRD FR-11.2 多屏拼接的纯算法部分）。
 *
 * 输入是两张连续截图**按固定步长采样后的行签名**：每行是一串量化灰度值。
 * 拼接的关键是找出「上一张的底部」与「下一张的顶部」重叠了多少行 —— 找到后
 * 只需拼接非重叠部分，避免长图里出现重复的成员。
 *
 * 为什么放在 domain：这是纯计算、不碰 Android；放在这里可以 100% JVM 单测，
 * 位图解码/绘制留在 `core/platform`。滚动截屏最容易出错的就是重叠算错，
 * 必须能被密集测试覆盖。
 */
object OverlapFinder {

    /** 行签名比较时允许的单点灰度误差（量化后 0..255）；抗截图压缩噪点。 */
    private const val PIXEL_TOLERANCE = 12

    /**
     * 一行里允许不匹配的采样点比例。
     *
     * 取值偏严格：拼接算错会导致**内容丢失**（比多出一行重复内容更糟），
     * 因此宁可漏判重叠（多拼一段），也不要误判。
     */
    private const val MAX_ROW_MISMATCH_RATIO = 0.10

    /**
     * 求重叠的采样行数。
     *
     * @param previous 上一张的行签名（从上到下）
     * @param next 下一张的行签名（从上到下）
     * @return 重叠的采样行数（`>= minOverlapRows`），找不到返回 null
     */
    fun findOverlapRows(
        previous: List<IntArray>,
        next: List<IntArray>,
        minOverlapRows: Int = 4,
    ): Int? {
        if (previous.isEmpty() || next.isEmpty()) return null
        val width = minOf(previous.first().size, next.first().size)
        if (width == 0) return null

        val maxOverlap = minOf(previous.size, next.size)
        // 从「重叠最多」开始试：滚动截屏通常大幅重叠，先试大重叠更符合预期，
        // 也避免把「恰好相似的少量行」当成重叠。
        for (overlap in maxOverlap downTo minOverlapRows) {
            val startInPrevious = previous.size - overlap
            var matched = 0
            var ok = true
            for (i in 0 until overlap) {
                if (rowsMatch(previous[startInPrevious + i], next[i], width)) {
                    matched++
                } else {
                    ok = false
                    break
                }
            }
            if (ok && matched == overlap) return overlap
        }
        return null
    }

    /** 两行是否认为是同一行内容。 */
    private fun rowsMatch(a: IntArray, b: IntArray, width: Int): Boolean {
        var mismatched = 0
        for (i in 0 until width) {
            if (kotlin.math.abs(a[i] - b[i]) > PIXEL_TOLERANCE) mismatched++
        }
        return mismatched.toDouble() / width <= MAX_ROW_MISMATCH_RATIO
    }

    /**
     * 把「重叠行数」换算成像素高度。
     *
     * @param sampledRowStride 采样步长（每多少像素取一行）
     */
    fun overlapPixels(overlapRows: Int, sampledRowStride: Int): Int {
        require(sampledRowStride > 0) { "采样步长必须为正：$sampledRowStride" }
        return overlapRows * sampledRowStride
    }
}
