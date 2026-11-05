package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.cocwar.next.domain.capture.OverlapFinder

/**
 * 多屏拼接（PRD FR-11.2）：把连续滚动截到的多张图拼成一张长图。
 *
 * 分工：重叠检测是纯算法（[OverlapFinder]，在 domain 里 100% JVM 测过）；
 * 本类只做「提行签名 / 裁掉重叠 / 画到长图」这些 Android 位图操作。
 *
 * 保守策略：**找不到重叠就不拼下一张**（宁可少拼，不要把重复内容画进长图，
 * 否则 OCR 会把同一名成员读两遍）。
 */
class ScrollCaptureStitcher(
    private val rowStride: Int = ROW_STRIDE_PX,
    private val columnSamples: Int = COLUMN_SAMPLES,
) {

    /** 拼接结果：长图 + 实际用到的张数。 */
    data class Result(val bitmap: Bitmap, val usedFrames: Int, val stitched: Boolean)

    /**
     * @param frames 自上而下的连续截图（第 1 张在最上）
     * @return 至少 1 张时返回结果；空列表返回 null
     */
    fun stitch(frames: List<Bitmap>): Result? {
        if (frames.isEmpty()) return null
        val first = frames.first()
        if (frames.size == 1) return Result(first, usedFrames = 1, stitched = false)

        val segments = mutableListOf<Segment>()
        var previousBitmap = first
        var previousSignature = rowSignatures(first)
        var previousHeight = first.height
        segments += Segment(first, topSkipPx = 0)

        for (index in 1 until frames.size) {
            val current = frames[index]
            val currentSignature = rowSignatures(current)
            val overlapRows = OverlapFinder.findOverlapRows(previousSignature, currentSignature)
            if (overlapRows == null) break
            val overlapPx = OverlapFinder.overlapPixels(overlapRows, rowStride)
            if (overlapPx >= current.height) break
            segments += Segment(current, topSkipPx = overlapPx)
            previousBitmap = current
            previousSignature = currentSignature
            previousHeight = current.height
            // previousBitmap/previousHeight 仅用于调试可读性，拼接本身不需要
            check(previousBitmap.height == previousHeight)
        }

        val totalHeight = segments.sumOf { it.height }
        val width = first.width
        val output = Bitmap.createBitmap(width, totalHeight.coerceAtMost(MAX_HEIGHT_PX), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        var drawnTop = 0
        for (segment in segments) {
            val remaining = output.height - drawnTop
            if (remaining <= 0) break
            val src = android.graphics.Rect(
                0,
                segment.topSkipPx,
                segment.bitmap.width,
                segment.bitmap.height,
            )
            val dst = android.graphics.Rect(0, drawnTop, width, drawnTop + segment.height)
            canvas.drawBitmap(segment.bitmap, src, dst, null)
            drawnTop += segment.height
        }
        return Result(output, usedFrames = segments.size, stitched = segments.size > 1)
    }

    /** 一段：某张图从 [topSkipPx] 开始往下都算新内容。 */
    private class Segment(val bitmap: Bitmap, val topSkipPx: Int) {
        val height: Int get() = (bitmap.height - topSkipPx).coerceAtLeast(0)
    }

    /** 按步长取行、按列采样成灰度签名，交给纯算法比较。 */
    internal fun rowSignatures(bitmap: Bitmap): List<IntArray> {
        val rows = ArrayList<IntArray>(bitmap.height / rowStride + 1)
        var y = 0
        while (y < bitmap.height) {
            val row = IntArray(columnSamples)
            for (index in 0 until columnSamples) {
                val x = (index * (bitmap.width - 1) / (columnSamples - 1)).coerceIn(0, bitmap.width - 1)
                val pixel = bitmap.getPixel(x, y)
                // 灰度：0.299R + 0.587G + 0.114B（整数近似，避免浮点开销）
                row[index] = (Color.red(pixel) * 77 + Color.green(pixel) * 150 + Color.blue(pixel) * 29) shr 8
            }
            rows += row
            y += rowStride
        }
        return rows
    }

    companion object {
        /** 行采样步长（像素）：20px 足够区分「同一行内容」，又能显著减少读取次数。 */
        const val ROW_STRIDE_PX = 20

        /** 每行采样列数。 */
        const val COLUMN_SAMPLES = 24

        /** 长图高度上限，避免 OOM（约 2 屏 1080p 高度 × 8 屏）。 */
        const val MAX_HEIGHT_PX = 20_000
    }
}
