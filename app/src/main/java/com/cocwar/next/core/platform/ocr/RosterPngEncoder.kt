package com.cocwar.next.core.platform.ocr

import android.graphics.Bitmap
import cococr.PngEncoder
import cococr.RgbImage
import cococr.roster.BufferedRgbImage
import java.io.ByteArrayOutputStream

/** 把 roster 模块的 BufferedRgbImage / 通用 RgbImage 编码成 Android PNG（OCR 上传用）。 */
internal object RosterPngEncoder : PngEncoder {

    override fun encode(im: RgbImage): ByteArray {
        val w = im.width
        val h = im.height
        val pixels = if (im is BufferedRgbImage) {
            im.pixelsRef()
        } else {
            IntArray(w * h) { index -> im.pixel(index % w, index / w) }
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        return out.toByteArray()
    }
}
