package cococr.jvm

import cococr.RgbImage
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** BufferedImage 适配。 */
class JvmImage(private val img: BufferedImage) : RgbImage {
    override val width: Int = img.width
    override val height: Int = img.height

    override fun pixel(x: Int, y: Int): Int {
        // TYPE_INT_ARGB/4BYTE_ABGR 等都会被 getRGB 统一为 0xAARRGGBB
        return img.getRGB(x, y)
    }

    override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage {
        // Python im.crop((x0, y0, x1, y1))：右/下边界开区间
        val sub = img.getSubimage(x0, y0, x1 - x0, y1 - y0)
        return JvmImage(sub)
    }

    /** PNG 无损导出（OCR 上传用，JPEG q92 会丢行，禁用）。 */
    fun toPngBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        ImageIO.write(img, "png", out)
        return out.toByteArray()
    }

    companion object {
        fun load(path: String): JvmImage {
            val img = ImageIO.read(File(path)) ?: error("cannot read image: " + path)
            // 统一转 ARGB，避免 getRGB 类型差异
            val argb = BufferedImage(img.width, img.height, BufferedImage.TYPE_INT_ARGB)
            val g = argb.createGraphics()
            g.drawImage(img, 0, 0, null)
            g.dispose()
            return JvmImage(argb)
        }
    }
}
