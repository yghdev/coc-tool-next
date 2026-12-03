package cococr

/**
 * 行条带 dHash：与花名册行指纹同一思路，纯 Kotlin、本地计算。
 * 只用于 OCR 前判断「是不是同一条视觉行」，不参与业务字段解析。
 */
object RowFingerprint {
    private const val SAME_THRESHOLD = 6

    fun dHashFull(image: RgbImage): Long {
        val cols = 9
        val rows = 8
        val gray = FloatArray(rows * cols)
        for (r in 0 until rows) {
            val y0 = image.height * r / rows
            val y1 = (image.height * (r + 1) / rows).coerceAtLeast(y0 + 1)
            for (c in 0 until cols) {
                val x0 = image.width * c / cols
                val x1 = (image.width * (c + 1) / cols).coerceAtLeast(x0 + 1)
                var sum = 0f
                var count = 0
                for (y in y0 until y1) for (x in x0 until x1) {
                    sum += image.gray(x, y)
                    count++
                }
                gray[r * cols + c] = if (count == 0) 0f else sum / count
            }
        }
        var hash = 0L
        for (r in 0 until rows) for (c in 0 until cols - 1) {
            if (gray[r * cols + c] > gray[r * cols + c + 1]) hash = hash or (1L shl (r * 8 + c))
        }
        return hash
    }

    fun same(a: Long, b: Long): Boolean =
        a != 0L && b != 0L && java.lang.Long.bitCount(a xor b) <= SAME_THRESHOLD

    /** 行图低分辨率灰度签名：用于跨帧重复行判断，比单 64 位 hash 更稳。 */
    fun signature(image: RgbImage, leftPercent: Int = 10, rightPercent: Int = 45): FloatArray {
        val cols = 32
        val rows = 16
        val x0 = (image.width * leftPercent / 100).coerceIn(0, image.width - 1)
        val x1 = (image.width * rightPercent / 100).coerceIn(x0 + 1, image.width)
        val out = FloatArray(rows * cols)
        for (r in 0 until rows) {
            val y0 = image.height * r / rows
            val y1 = (image.height * (r + 1) / rows).coerceAtLeast(y0 + 1)
            for (c in 0 until cols) {
                val sx0 = x0 + (x1 - x0) * c / cols
                val sx1 = (x0 + (x1 - x0) * (c + 1) / cols).coerceAtLeast(sx0 + 1)
                var sum = 0f
                var count = 0
                for (y in y0 until y1) for (x in sx0 until sx1) {
                    sum += image.gray(x, y)
                    count++
                }
                out[r * cols + c] = if (count == 0) 0f else sum / count
            }
        }
        return out
    }

    /**
     * 行带的「整行高度 × 横向降采样」灰度签名，专供跨帧重叠行比对：
     * 保留 y 全分辨率（滚动错位是纵向的），x 只留 [leftPercent, rightPercent] 区间。
     */
    fun bandSignature(image: RgbImage, leftPercent: Int = 2, rightPercent: Int = 55, cols: Int = 256): FloatArray {
        val x0 = (image.width * leftPercent / 100).coerceIn(0, image.width - 1)
        val x1 = (image.width * rightPercent / 100).coerceIn(x0 + 1, image.width)
        val n = cols.coerceAtLeast(1)
        val out = FloatArray(image.height * n)
        for (c in 0 until n) {
            val sx0 = x0 + (x1 - x0) * c / n
            val sx1 = (x0 + (x1 - x0) * (c + 1) / n).coerceAtLeast(sx0 + 1)
            for (y in 0 until image.height) {
                var sum = 0f
                var count = 0
                for (x in sx0 until sx1) {
                    sum += image.gray(x, y)
                    count++
                }
                out[y * n + c] = if (count == 0) 0f else sum / count
            }
        }
        return out
    }

    fun sameSignature(a: FloatArray, b: FloatArray, threshold: Float = 1.5f): Boolean {
        if (a.size != b.size || a.isEmpty()) return false
        var sum = 0f
        for (i in a.indices) sum += kotlin.math.abs(a[i] - b[i])
        return sum / a.size <= threshold
    }
}