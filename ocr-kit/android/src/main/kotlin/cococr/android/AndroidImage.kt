package cococr.android

import android.graphics.Bitmap
import cococr.RgbImage

/**
 * Bitmap -> RgbImage 适配：一次性 getPixels 缓存行主序 ARGB，
 * pixel(x,y) 直接索引（几何/数星在裁剪图上高频调用）。
 */
class AndroidImage(private val bmp: Bitmap) : RgbImage {
    private val w: Int = bmp.width
    private val h: Int = bmp.height
    private val px: IntArray = IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }

    override val width: Int get() = w
    override val height: Int get() = h

    /** ARGB_INT 即 0xAARRGGBB（Bitmap.getPixel 语义）。 */
    override fun pixel(x: Int, y: Int): Int = px[y * w + x]

    override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage =
        AndroidImage(Bitmap.createBitmap(bmp, x0, y0, x1 - x0 + 1, y1 - y0 + 1))

    companion object {
        /** 平台 PngEncoder：Bitmap.compress PNG（无损）。 */
        fun pngBytes(im: RgbImage): ByteArray {
            val out = java.io.ByteArrayOutputStream()
            (im as AndroidImage).bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            return out.toByteArray()
        }
    }
}
