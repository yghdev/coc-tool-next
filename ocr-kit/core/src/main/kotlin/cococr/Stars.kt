package cococr

/**
 * 星数检测（verify_full.py:222-253 count_row/detect_stars + verify_ocr.py classify）。
 * classify：三尺度窗口重采样 32x32 -> CNN，取 class0 概率最大的尺度，返回该尺度 argmax。
 */
object Stars {
    /** cv2.INTER_AREA 等价重采样（AreaResize 面积加权，已对齐）。 */
    private fun resize32(g: FloatArray, w: Int, h: Int, cx: Int, cy: Int, s: Int): FloatArray? {
        // Python g[cy-s//2 : cy+s//2] 长度 = (s//2)*2，奇数 s 比 s 小 1
        val half = s / 2
        val n = half * 2
        if (n < 8) return null
        val x0 = cx - half
        val y0 = cy - half
        if (x0 < 0 || y0 < 0 || x0 + n > w || y0 + n > h) {
            // Python 切片越界自动截断：裁剪到图像范围
            val xa = maxOf(0, x0); val ya = maxOf(0, y0)
            val xe = minOf(w, x0 + n); val ye = minOf(h, y0 + n)
            val sw = xe - xa; val sh = ye - ya
            if (sh < 8 || sw < 8) return null
            val sub = FloatArray(sw * sh)
            for (r in 0 until sh) System.arraycopy(g, ya * w + xa + r * w, sub, r * sw, sw)
            return AreaResize.resize(sub, sw, sh, 32, 32)
        }
        val sub = FloatArray(n * n)
        for (r in 0 until n) System.arraycopy(g, y0 * w + x0 + r * w, sub, r * n, n)
        return AreaResize.resize(sub, n, n, 32, 32)
    }

    /** verify_ocr.py classify()。 */
    fun classify(cnn: StarCnn, g: FloatArray, w: Int, h: Int, cx: Int, cy: Int, size: Int): Int? {
        var best: FloatArray? = null
        for (scale in doubleArrayOf(0.85, 1.0, 1.18)) {
            val s = maxOf(10, (size * scale).toInt())
            val q = resize32(g, w, h, cx, cy, s) ?: continue
            for (i in q.indices) q[i] /= 255f
            val p = cnn.probs(q)
            if (best == null || p[0] > best[0]) best = p
        }
        if (best == null) return null
        return best.indices.maxBy { best[it] }
    }

    /** verify_full.py count_row()。 */
    fun countRow(cnn: StarCnn, g: FloatArray, w: Int, h: Int, bx0: Int, cy: Int, pitch: Double): Int {
        var n = 0
        val x0 = (bx0 - 1.00 * pitch).toInt()
        val x1 = (bx0 - 0.15 * pitch).toInt()
        val step = (x1 - x0) / 3.0
        val size = (0.22 * pitch).toInt()
        for (k in intArrayOf(-1, 1)) {
            val cyy = (cy + k * 0.19 * pitch).toInt()
            for (m in 0..2) {
                val cx = (x0 + (m + 0.5) * step).toInt()
                if (classify(cnn, g, w, h, cx, cyy, size) == 0) n++
            }
        }
        return n
    }

    /** verify_full.py detect_stars()。返回 (每行星数, pitch)。 */
    fun detectStars(cnn: StarCnn, im: RgbImage): Pair<List<Int>, Double>? {
        val box = Geometry.panelBox(im) ?: return null
        val bd = Geometry.badgeRows(im, box) ?: return null
        val bx0 = bd.first
        val rows = bd.second
        val centers = rows.map { (it[0] + it[1]) / 2.0 }
        val pitch = if (centers.size > 1) {
            val diffs = centers.zipWithNext { a, b -> b - a }.sorted()
            Geometry.median(diffs)
        } else {
            maxOf(80.0, 0.085 * im.width)
        }
        val w = im.width
        val g = FloatArray(w * im.height) { i -> im.gray(i % w, i / w).toFloat() }
        val vals = centers.map { countRow(cnn, g, w, im.height, bx0, it.toInt(), pitch) }
        return vals to pitch
    }
}
