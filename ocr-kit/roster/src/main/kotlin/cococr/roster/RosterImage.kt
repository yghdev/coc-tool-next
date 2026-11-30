package cococr.roster

import cococr.RgbImage
import kotlin.math.ceil

/** 内存位图：裁剪 / 缩放 / 拼接统一用它，便于 PNG 编码与 JVM 单测。 */
class BufferedRgbImage(
    override val width: Int,
    override val height: Int,
    private val pixels: IntArray,
) : RgbImage {

    init {
        require(width > 0 && height > 0) { "图片尺寸必须为正：${width}x${height}" }
        require(pixels.size == width * height) { "像素数与尺寸不一致" }
    }

    override fun pixel(x: Int, y: Int): Int = pixels[y * width + x]

    override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage {
        val w = (x1 - x0).coerceAtLeast(1)
        val h = (y1 - y0).coerceAtLeast(1)
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val sy = (y0 + y).coerceIn(0, height - 1)
            for (x in 0 until w) {
                out[y * w + x] = pixels[sy * width + (x0 + x).coerceIn(0, width - 1)]
            }
        }
        return BufferedRgbImage(w, h, out)
    }

    /** PNG 编码器可以直接拿这个数组，避免逐像素 getPixel。 */
    fun pixelsRef(): IntArray = pixels

    companion object {
        fun filled(width: Int, height: Int, color: Int): BufferedRgbImage =
            BufferedRgbImage(width, height, IntArray(width * height) { color })
    }
}

/** 纯 Kotlin 的图像拼装工具（不依赖 AWT / Android）。 */
object RosterImages {

    /** 横向拼接，[gap] 为白色间隔；用于「名次条 + 名字条」组合成一个格子。 */
    fun composeHorizontal(parts: List<RgbImage>, gap: Int, background: Int): BufferedRgbImage {
        require(parts.isNotEmpty()) { "至少一段" }
        val height = parts.maxOf { it.height }
        val width = parts.sumOf { it.width } + gap * (parts.size - 1)
        val out = IntArray(width * height) { background }
        var x0 = 0
        for (part in parts) {
            for (y in 0 until part.height) {
                for (x in 0 until part.width) {
                    out[y * width + x0 + x] = part.pixel(x, y)
                }
            }
            x0 += part.width + gap
        }
        return BufferedRgbImage(width, height, out)
    }

    /**
     * 把 [cells] 按 [columns] 列拼成网格。
     *
     * 每个格子先按 [scale] 最近邻放大到统一尺寸（取所有格子最大宽高），
     * 再用 [gap] 的网格底色分隔。网格由 App 自己绘制，单元格顺序是确定的，
     * 后续解析按「行列 → (帧, 行号)」映射，不依赖 OCR 返回坐标。
     */
    fun montage(
        cells: List<RgbImage>,
        columns: Int,
        scale: Int,
        gap: Int,
        background: Int,
        grid: Int,
    ): BufferedRgbImage {
        require(cells.isNotEmpty()) { "没有可拼接的格子" }
        require(columns > 0) { "列数必须为正" }
        require(scale > 0) { "放大倍数必须为正" }
        val cellW = cells.maxOf { it.width } * scale
        val cellH = cells.maxOf { it.height } * scale
        val rows = ceil(cells.size.toDouble() / columns).toInt()
        val width = columns * cellW + (columns + 1) * gap
        val height = rows * cellH + (rows + 1) * gap
        val out = IntArray(width * height) { background }
        cells.forEachIndexed { index, cell ->
            val col = index % columns
            val row = index / columns
            val left = gap + col * (cellW + gap)
            val top = gap + row * (cellH + gap)
            // 格子底（白）+ 1px 边框（浅灰），诱导表格 OCR 按格返回。
            for (y in 0 until cellH) {
                for (x in 0 until cellW) {
                    val onBorder = x == 0 || y == 0 || x == cellW - 1 || y == cellH - 1
                    out[(top + y) * width + left + x] = if (onBorder) grid else background
                }
            }
            for (y in 0 until cellH) {
                val sy = (y / scale).coerceIn(0, cell.height - 1)
                for (x in 0 until cellW) {
                    val sx = (x / scale).coerceIn(0, cell.width - 1)
                    out[(top + y) * width + left + x] = cell.pixel(sx, sy)
                }
            }
        }
        return BufferedRgbImage(width, height, out)
    }
}
