package cococr

/**
 * 一条实际上传的行：条带图 + 它在识别结果里的位置。
 *
 * [rank] 与 [name] 是 OCR 解析出来的值，只用于界面标注与排序；条带本身才是溯源证据。
 * [source] 是来源帧名（战报）或请求 id（花名册），便于反查原始截图。
 */
data class TraceRow(
    val image: RgbImage,
    val rank: Int,
    val name: String,
    val source: String,
)

/**
 * 上传行溯源长图：把实际上传的行条带按顺序纵向拼成一张图。
 *
 * 为什么在 core：拼接是纯几何，JVM 与 Android 共用；编码与压缩交给平台层。
 * 为什么不做文字标注：条带左侧本来就带着名次数字，core 又是纯 Kotlin 没有字体。
 */
object TraceMontage {

    /** 行间分隔线高度（像素）；两行紧贴会看成一行，留一条灰线更好数。 */
    const val GAP: Int = 2

    /** 分隔线颜色：中性灰，与行内浅色底区分但不抢眼。 */
    private const val SEPARATOR: Int = 0xFFB0B0B0.toInt()

    /**
     * 纵向拼接。
     *
     * 行宽可能不一致（战报与花名册面板宽度不同），统一取最大宽、右侧补分隔色；
     * 不做缩放——缩放留给编码层一次性完成，避免两次重采样。
     *
     * @param rows 按上传顺序排列的行条带
     * @return 长图；[rows] 为空时返回 null（没有可上传的行就没有溯源图）
     */
    fun compose(rows: List<RgbImage>, gap: Int = GAP): RgbImage? {
        if (rows.isEmpty()) return null
        val gapPx = gap.coerceAtLeast(0)
        val width = rows.maxOf { it.width }
        val height = rows.sumOf { it.height } + gapPx * (rows.size - 1)
        if (width <= 0 || height <= 0) return null
        val out = IntArray(width * height) { SEPARATOR }
        var y0 = 0
        for (row in rows) {
            for (y in 0 until row.height) {
                val base = (y0 + y) * width
                for (x in 0 until row.width) {
                    out[base + x] = row.pixel(x, y)
                }
            }
            y0 += row.height + gapPx
        }
        return BufferedTraceImage(width, height, out)
    }

    /** 拼接结果的最小实现；编码层可直接读 [pixelsRef] 免逐像素取值。 */
    class BufferedTraceImage(
        override val width: Int,
        override val height: Int,
        private val pixels: IntArray,
    ) : RgbImage {

        init {
            require(width > 0 && height > 0) { "长图尺寸必须为正：${width}x${height}" }
            require(pixels.size == width * height) { "像素数与尺寸不一致" }
        }

        override fun pixel(x: Int, y: Int): Int = pixels[y * width + x]

        fun pixelsRef(): IntArray = pixels

        override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage {
            val w = (x1 - x0).coerceAtLeast(1)
            val h = (y1 - y0).coerceAtLeast(1)
            val sub = IntArray(w * h)
            for (y in 0 until h) {
                val sy = (y0 + y).coerceIn(0, height - 1)
                for (x in 0 until w) {
                    sub[y * w + x] = pixels[sy * width + (x0 + x).coerceIn(0, width - 1)]
                }
            }
            return BufferedTraceImage(w, h, sub)
        }
    }
}
