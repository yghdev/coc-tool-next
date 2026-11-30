package com.cocwar.next.core.platform.capture

import android.graphics.Bitmap
import cococr.Geometry
import cococr.RgbImage
import cococr.android.AndroidImage
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.capture.ScreenshotKindDecision

/** 一张截图（或一次截屏的首帧）的分类结果。 */
data class ScreenshotClassification(
    val kind: ScreenshotKind,
    val decision: ScreenshotKindDecision,
    val confidence: Float,
)

/**
 * 战报 / 花名册截图分类（PRD FR-11.5 扩展）。
 *
 * 只用像素统计，不联网：
 * - 花名册每行最左是绿色名次徽章 → 左侧绿色行数；
 * - 战报每行最右是黄色星章 → 右侧金色行数。
 *
 * 在 23 张真机素材上（9 花名册 + 14 战报）实测 23/23 正确；
 * 阈值按比例计算，不依赖具体分辨率。
 */
object ScreenshotClassifier {

    private const val GREEN_MIN = 110
    private const val GREEN_DELTA = 15
    private const val GOLD_R = 175
    private const val GOLD_G = 140
    private const val GOLD_B_MAX = 150
    private const val MIN_GREEN_RATIO = 0.15f
    private const val MIN_GOLD_RATIO = 0.10f

    fun classify(bitmap: Bitmap): ScreenshotClassification {
        val image = AndroidImage(bitmap)
        val panel = Geometry.panelBox(image)
        if (panel == null) return unknown()

        val x0 = panel[0]
        val y0 = panel[1]
        val x1 = panel[2]
        val y1 = panel[3]
        val width = x1 - x0 + 1
        val height = y1 - y0 + 1
        if (width < 100 || height < 100) return unknown()

        val bands = Geometry.rowBands(
            im = image,
            x0 = x0 + width * 8 / 100,
            x1 = x0 + width * 80 / 100,
            minH = (height / 80).coerceAtLeast(18),
        )
        if (bands.isEmpty()) return unknown()

        val leftEnd = x0 + (width * 0.07f).toInt()
        val rightStart = x1 - (width * 0.08f).toInt()
        var greenRows = 0
        var goldRows = 0
        for (band in bands) {
            val top = band[0].coerceAtLeast(y0)
            val bottom = band[1].coerceAtMost(y1)
            if (bottom <= top) continue
            val bandHeight = bottom - top + 1
            if (greenRatio(image, x0, leftEnd, top, bottom, bandHeight)) greenRows++
            if (goldRatio(image, rightStart, x1, top, bottom, bandHeight)) goldRows++
        }

        val decision = ScreenshotKindDecision.decide(greenRows, goldRows)
        val confidence = when (decision.kind) {
            ScreenshotKind.ROSTER -> (greenRows / 6f).coerceIn(0f, 1f)
            ScreenshotKind.WAR -> (goldRows / 6f).coerceIn(0f, 1f)
            ScreenshotKind.UNKNOWN -> 0f
        }
        return ScreenshotClassification(decision.kind, decision, confidence)
    }

    /**
     * 一批截图按多帧投票：花名册首帧可能是部落介绍页，不能只看首帧。
     * 任意帧出现花名册特征且没有战报特征时判花名册；反之判战报；都没有则 UNKNOWN。
     */
    fun classifyBatch(bitmaps: List<Bitmap>): ScreenshotClassification {
        if (bitmaps.isEmpty()) return unknown()
        val results = bitmaps.map { classify(it) }
        val roster = results.filter { it.kind == ScreenshotKind.ROSTER }
        val war = results.filter { it.kind == ScreenshotKind.WAR }
        return when {
            roster.isNotEmpty() && war.isEmpty() -> roster.maxByOrNull { it.confidence } ?: unknown()
            war.isNotEmpty() && roster.isEmpty() -> war.maxByOrNull { it.confidence } ?: unknown()
            roster.isNotEmpty() && war.isNotEmpty() -> {
                val bestRoster = roster.maxByOrNull { it.confidence }
                val bestWar = war.maxByOrNull { it.confidence }
                if ((bestRoster?.confidence ?: 0f) >= (bestWar?.confidence ?: 0f)) bestRoster ?: unknown() else bestWar ?: unknown()
            }
            else -> unknown()
        }
    }

    private fun greenRatio(
        im: RgbImage,
        fromX: Int,
        toX: Int,
        top: Int,
        bottom: Int,
        bandHeight: Int,
    ): Boolean {
        var green = 0
        for (y in top..bottom) {
            for (x in fromX until toX) {
                val r = im.r(x, y)
                val g = im.g(x, y)
                val b = im.b(x, y)
                if (g > GREEN_MIN && g > r + GREEN_DELTA && g > b + GREEN_DELTA) green++
            }
        }
        return green.toFloat() / (bandHeight * (toX - fromX)) >= MIN_GREEN_RATIO
    }

    private fun goldRatio(
        im: RgbImage,
        fromX: Int,
        toX: Int,
        top: Int,
        bottom: Int,
        bandHeight: Int,
    ): Boolean {
        var gold = 0
        for (y in top..bottom) {
            for (x in fromX until toX) {
                if (im.r(x, y) > GOLD_R && im.g(x, y) > GOLD_G && im.b(x, y) < GOLD_B_MAX) gold++
            }
        }
        return gold.toFloat() / (bandHeight * (toX - fromX)) >= MIN_GOLD_RATIO
    }

    private fun unknown(): ScreenshotClassification =
        ScreenshotClassification(
            kind = ScreenshotKind.UNKNOWN,
            decision = ScreenshotKindDecision.decide(0, 0),
            confidence = 0f,
        )
}