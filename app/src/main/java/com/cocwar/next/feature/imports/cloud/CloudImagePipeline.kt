package com.cocwar.next.feature.imports.cloud

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 解码相册图片的替换缝：Robolectric 测试注入内存 Bitmap，不需要真实相册 Uri。
 */
internal fun interface CloudImageSource {
    fun load(uri: Uri): Bitmap?
}

/**
 * JPEG 压缩的替换缝：测试注入固定字节并断言 `maxSide` / `quality` 传参。
 */
internal fun interface CloudImageCompressor {
    fun compress(bitmap: Bitmap, maxSide: Int, quality: Int): ByteArray
}

/**
 * 等比例缩放尺寸（长边不超过 [maxSide]）：压缩前先缩，避免把 4K 截图原样上传。
 * 纯函数，便于 JVM 直接断言尺寸规则。
 */
internal fun scaledSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
    require(width > 0 && height > 0) { "图片尺寸必须为正：${width}x$height" }
    require(maxSide > 0) { "maxSide 必须为正：$maxSide" }
    val longest = max(width, height)
    if (longest <= maxSide) return width to height
    val scale = maxSide.toDouble() / longest
    return (width * scale).roundToInt().coerceAtLeast(1) to
        (height * scale).roundToInt().coerceAtLeast(1)
}

/**
 * Android 相册图片解码（ImageDecoder 优先，失败回退 BitmapFactory）。
 *
 * 解码时长边先限制到 [MAX_DECODE_SIDE]，避免大截图解码时 OOM；
 * 真正的上传尺寸仍由 `profile.imageMaxSide` 在压缩阶段决定。
 */
internal class AndroidCloudImageSource(
    private val contentResolver: ContentResolver,
) : CloudImageSource {

    override fun load(uri: Uri): Bitmap? =
        decodeWithImageDecoder(uri) ?: decodeWithBitmapFactory(uri)

    private fun decodeWithImageDecoder(uri: Uri): Bitmap? = try {
        val source = ImageDecoder.createSource(contentResolver, uri)
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // 软件分配：后续要 getPixel 做裁剪启发式，硬件位图不可读。
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val width = info.size.width
            val height = info.size.height
            val longest = max(width, height)
            if (longest > MAX_DECODE_SIDE) {
                val scale = MAX_DECODE_SIDE.toDouble() / longest
                decoder.setTargetSize(
                    (width * scale).roundToInt().coerceAtLeast(1),
                    (height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun decodeWithBitmapFactory(uri: Uri): Bitmap? = try {
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        }
    } catch (e: Exception) {
        null
    }

    private companion object {
        /** 解码时长边上限；上传前还会按 profile 再缩一次。 */
        const val MAX_DECODE_SIDE: Int = 2048
    }
}

/** Android JPEG 压缩：先按长边等比缩放，再以给定质量编码。 */
internal class AndroidCloudImageCompressor : CloudImageCompressor {

    override fun compress(bitmap: Bitmap, maxSide: Int, quality: Int): ByteArray {
        val (targetWidth, targetHeight) = scaledSize(bitmap.width, bitmap.height, maxSide)
        val scaled = if (targetWidth == bitmap.width && targetHeight == bitmap.height) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        }
        val output = ByteArrayOutputStream()
        val encoded = scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(30, 100), output)
        if (scaled !== bitmap) scaled.recycle()
        return if (encoded) output.toByteArray() else ByteArray(0)
    }
}
