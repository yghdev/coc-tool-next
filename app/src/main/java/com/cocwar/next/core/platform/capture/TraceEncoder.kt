package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import cococr.RgbImage
import cococr.TraceMontage
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/** 编码结果：落盘后的实际尺寸与字节数。 */
data class TraceEncoded(val width: Int, val height: Int, val bytes: Long)

/**
 * 上传行溯源长图编码器（PRD FR-7.7）。
 *
 * 为什么是 JPEG 而不是 PNG：长图动辄 1500×4600，PNG 无损要 3–6MB；
 * 行条带是界面截图，JPEG q88 在 1080 宽下肉眼无差，体积降到约 1/8。
 *
 * 缩放只做一次：拼接时按原始像素拼，编码时统一缩到 [MAX_WIDTH]，避免两次重采样。
 */
object TraceEncoder {

    /** 长图最大宽度；1080 足够看清行内小字，又能把体积压下来。 */
    const val MAX_WIDTH: Int = 1080

    /** JPEG 质量；88 是「肉眼无差」与体积的实测平衡点。 */
    const val QUALITY: Int = 88

    /**
     * 把长图编码成 JPEG 写到 [target]。
     *
     * @return 实际落盘的尺寸与字节数；编码失败抛异常，由调用方 runCatching 兜住
     */
    fun encodeToFile(image: RgbImage, target: File): TraceEncoded {
        val scale = minOf(1.0, MAX_WIDTH.toDouble() / image.width)
        val w = (image.width * scale).roundToInt().coerceAtLeast(1)
        val h = (image.height * scale).roundToInt().coerceAtLeast(1)
        val src = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        try {
            val pixels = if (image is TraceMontage.BufferedTraceImage) {
                image.pixelsRef()
            } else {
                IntArray(image.width * image.height) { i -> image.pixel(i % image.width, i / image.width) }
            }
            src.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val scaled = if (w == image.width && h == image.height) {
                src
            } else {
                Bitmap.createScaledBitmap(src, w, h, true)
            }
            try {
                target.parentFile?.mkdirs()
                FileOutputStream(target).use { out ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, out)
                }
            } finally {
                if (scaled !== src) scaled.recycle()
            }
        } finally {
            src.recycle()
        }
        return TraceEncoded(w, h, target.length())
    }

    /** 只读尺寸（不解全图）：给界面预估布局用。 */
    fun sizeOf(file: File): Pair<Int, Int>? {
        if (!file.isFile) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        return opts.outWidth to opts.outHeight
    }
}
