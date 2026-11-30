package cococr.roster

import cococr.RgbImage

/**
 * 花名册行的 dHash 指纹（纯 Kotlin，不依赖平台）。
 *
 * 取行图像「名字区域」（默认横向 20%–80%，避开左侧可能被在线绿点遮挡的名次徽章），
 * 缩成 9×8 灰度网格后比较相邻像素，得到 64 位指纹。
 *
 * 用途：名字 OCR 出错、名字为空或同名不同人时，用指纹距离判断是不是同一行。
 */
object RosterFingerprint {

    /** 两个指纹的 Hamming 距离。 */
    fun distance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    /** 两个指纹 Hamming 距离 ≤ 6 视为同一行（同一台设备、同一批截图的经验阈值）。 */
    const val SAME_THRESHOLD: Int = 6

    /** 整行身份图指纹（不再二次裁掉左侧徽章区）。 */
    fun dHashFull(image: RgbImage): Long = dHash(image, leftPercent = 0, rightPercent = 100)

    fun dHash(image: RgbImage, leftPercent: Int = 20, rightPercent: Int = 80): Long {
        val x0 = (image.width * leftPercent / 100).coerceIn(0, image.width - 1)
        val x1 = (image.width * rightPercent / 100).coerceIn(x0 + 1, image.width)
        val w = (x1 - x0).coerceAtLeast(9)
        val cols = 9
        val rows = 8
        val gray = FloatArray(rows * cols)
        for (r in 0 until rows) {
            val y0 = image.height * r / rows
            val y1 = (image.height * (r + 1) / rows).coerceAtLeast(y0 + 1)
            for (c in 0 until cols) {
                val sx0 = x0 + w * c / cols
                val sx1 = (x0 + w * (c + 1) / cols).coerceAtLeast(sx0 + 1)
                var sum = 0f
                var count = 0
                for (y in y0 until y1) for (x in sx0 until sx1) {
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

    fun hamming(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

    fun same(a: Long, b: Long): Boolean = a != 0L && b != 0L && hamming(a, b) <= SAME_THRESHOLD
}