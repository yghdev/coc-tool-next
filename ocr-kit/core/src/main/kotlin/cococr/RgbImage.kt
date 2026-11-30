package cococr

/**
 * 最小像素抽象：core 只依赖这个接口，JVM/Android 各自提供实现。
 * 像素打包为 0xAARRGGBB，与 android.graphics.Bitmap.getPixel 兼容。
 */
interface RgbImage {
    val width: Int
    val height: Int

    fun pixel(x: Int, y: Int): Int

    fun r(x: Int, y: Int): Int = (pixel(x, y) shr 16) and 0xFF
    fun g(x: Int, y: Int): Int = (pixel(x, y) shr 8) and 0xFF
    fun b(x: Int, y: Int): Int = pixel(x, y) and 0xFF

    /** PIL convert("L") 同口径灰度：L = (R*19595 + G*38470 + B*7471 + 0x8000) >> 16。 */
    fun gray(x: Int, y: Int): Float {
        val v = pixel(x, y)
        return (((((v shr 16) and 0xFF) * 19595 + ((v shr 8) and 0xFF) * 38470 + (v and 0xFF) * 7471 + 0x8000) shr 16)).toFloat()
    }

    /** 裁剪子图（右、下边界开区间；与 Python Image.crop 一致）。 */
    fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage
}
