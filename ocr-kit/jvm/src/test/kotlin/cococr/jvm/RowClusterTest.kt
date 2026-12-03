package cococr.jvm

import cococr.OcrRow
import cococr.RowCluster
import cococr.RowObservation
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 识别后行聚类（PRD FR-7.7）：判错的代价只能是「多一行」，绝不能少一行。
 *
 * 背景：真机 9 帧战报识别出 35 行，旧实现（OCR 前按像素去重）把 rank 2/7/16
 * 三条「0 星 · 未使用」的真实行当成重复行删掉，长图只剩 32 行。
 */
class RowClusterTest {

    private fun signature(seed: Int): FloatArray {
        // 32 列 × 16 行；不同 seed 造不同的灰度分布，模拟不同成员行的条带。
        val cols = 32
        val rows = 16
        val out = FloatArray(rows * cols)
        for (r in 0 until rows) for (c in 0 until cols) {
            out[r * cols + c] = ((seed * 37 + r * 11 + c * 7) % 200).toFloat()
        }
        return out
    }

    private fun obs(
        frame: String,
        frameOrder: Int,
        rank: Int,
        name: String,
        seed: Int,
    ): RowObservation = RowObservation(
        frame = frame,
        frameOrder = frameOrder,
        stripIndex = rank,
        signature = signature(seed),
        row = OcrRow(rank = rank, name = name),
        strip = JvmImage(BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB)),
    )

    @Test
    fun sameNameAndSameRankMerges() {
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 5, "海阔天空", 1),
                obs("f2", 1, 5, "海阔天空", 2),
            ),
        )
        assertEquals(1, groups.size, "同名次同名字是同一行，必须合并")
    }

    /**
     * v3.7 起允许同名成员：真机 1795182287747 组里「晚风」在第 12 名和第 16 名各一位，
     * 两条都是 0 星·未使用、条带只差 1.55%（像素分不开）。名次不同就不合并——
     * 多留一行的代价远小于把两位真人并成一位（那会让整批按缺行失败）。
     */
    @Test
    fun sameNameButDifferentRankStaysApart() {
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 12, "晚风", 1),
                obs("f2", 1, 16, "晚风", 2),
            ),
        )
        assertEquals(2, groups.size, "同名不同名次是两位成员，不得合并")
    }

    @Test
    fun sameNameWithMissingRankStillMerges() {
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 0, "海阔天空", 1),
                obs("f2", 1, 5, "海阔天空", 2),
            ),
        )
        assertEquals(1, groups.size, "名次缺失时按名字合并，避免多出重复行")
    }

    @Test
    fun differentNamesNeverMergeEvenIfPixelsAlike() {
        // 同一名次、像素完全一致，但名字不同 —— 是两个不同成员，绝不能合并。
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 7, "鱼总王朝", 3),
                obs("f2", 1, 7, "爸爸", 3),
            ),
        )
        assertEquals(2, groups.size, "名字不同不得合并")
    }

    @Test
    fun sameFrameRowsNeverMerge() {
        // 一帧里同一行只会出现一次；同帧两条必是不同成员。
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 2, "同一个人", 4),
                obs("f1", 0, 3, "同一个人", 4),
            ),
        )
        assertEquals(2, groups.size, "同帧两条不得合并")
    }

    @Test
    fun emptyNamesNeedSameRankAndPixels() {
        val same = RowCluster.group(
            listOf(
                obs("f1", 0, 16, "", 5),
                obs("f2", 1, 16, "", 5),
            ),
        )
        assertEquals(1, same.size, "空名 + 同名次 + 同像素应合并")

        val diffRank = RowCluster.group(
            listOf(
                obs("f1", 0, 16, "", 5),
                obs("f2", 1, 17, "", 5),
            ),
        )
        assertEquals(2, diffRank.size, "空名但名次不同不得合并")
    }

    @Test
    fun threeRowsWithSameRankButDifferentNamesAllSurvive() {
        // 名次 OCR 读错导致三行撞名次：三条都要留下（这正是真机丢行的场景）。
        val groups = RowCluster.group(
            listOf(
                obs("f1", 0, 2, "甲", 10),
                obs("f1", 0, 2, "乙", 11),
                obs("f1", 0, 2, "丙", 12),
            ),
        )
        assertEquals(3, groups.size, "撞名次的不同成员必须全部保留")
    }
}
