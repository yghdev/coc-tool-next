package cococr.jvm

import cococr.OcrRow
import cococr.RowCluster
import cococr.RowObservation
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 回归锁：**名次都读到且不同时，绝不合并**（丢真人比多一行严重得多）。
 *
 * 真机取证（ocr-train 9 组素材，5 组触发「识别缺行：只得到 N 行，但名次跨度是 M」）：
 * 旧判据只看「名次 / 星数 / 两次进攻」两票，而 0 星行没有星数区分度、
 * 多人打同一个对手打出同样摧毁率也很常见，于是两条不同成员被并成一条：
 *   k摸gi(33) / 棠怜(35) / sjq(8)
 *   曦曦曦曦…痕(30) / 水晶便便(33) / 下雨逢春(29) / wwwe(13)
 *   百花齐放:龙鲤(42) / 百花齐放:墨者(35)
 */
class RowClusterOverMergeTest {

    private fun obs(frame: String, order: Int, row: OcrRow) = RowObservation(
        frame = frame,
        frameOrder = order,
        stripIndex = row.rank,
        signature = FloatArray(32 * 16),
        row = row,
        strip = JvmImage(BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB)),
    )

    @Test
    fun differentRanksNeverMergeEvenWhenEverythingElseMatches() {
        // 真机案例：rank 33 的 k摸gi 与 rank 35 的棠怜，两次进攻的对手与摧毁率几乎一样。
        val a = OcrRow(rank = 33, name = "k摸gi", stars = 0, a1t = "35", a1p = 100, a2t = "1", a2p = 52)
        val b = OcrRow(rank = 35, name = "棠怜", stars = 0, a1t = "35", a1p = 100, a2t = "34", a2p = 100)
        assertFalse(RowCluster.sameByFields(a, b), "名次都读到且不同 → 不可能是同一行")
        assertEquals(2, RowCluster.group(listOf(obs("f1", 0, a), obs("f2", 1, b))).size)
    }

    @Test
    fun differentRanksWithSamePrefixNamesStayApart() {
        // 真机案例：百花齐放:龙鲤（rank 42）与 百花齐放:墨者（rank 35）是同前缀的两个人。
        val a = OcrRow(rank = 42, name = "百花齐放:龙鲤", stars = 0, a1t = "30", a1p = 100)
        val b = OcrRow(rank = 35, name = "百花齐放:墨者", stars = 0, a1t = "30", a1p = 100)
        assertFalse(RowCluster.sameByFields(a, b))
        assertEquals(2, RowCluster.group(listOf(obs("f1", 0, a), obs("f2", 1, b))).size)
    }

    @Test
    fun fourDifferentRanksAllSurvive() {
        // 真机案例：同一批里四条不同成员被一条链式合并吃掉三条。
        val rows = listOf(
            obs("f1", 0, OcrRow(rank = 30, name = "曦曦曦曦曦曦曦曦曦曦曦曦痕", stars = 0, a1t = "1", a1p = 100)),
            obs("f2", 1, OcrRow(rank = 33, name = "水晶便便", stars = 0, a1t = "1", a1p = 100)),
            obs("f3", 2, OcrRow(rank = 29, name = "下雨逢春", stars = 0, a1t = "1", a1p = 100)),
            obs("f4", 3, OcrRow(rank = 13, name = "wwwe", stars = 0, a1t = "1", a1p = 100)),
        )
        assertEquals(4, RowCluster.group(rows).size)
    }

    @Test
    fun sameRankStillMergesWhenNameMisread() {
        // 名次一致 + 一次进攻一致（真机 GuoAn / QuoAn 的实际字段）：必须合并，
        // 否则同一行会被导出两次。这是「多一行」的另一面，不能为了防合并把它弄丢。
        val a = OcrRow(rank = 5, name = "GuoAn", stars = 0, a1t = "8", a1p = 100)
        val b = OcrRow(rank = 5, name = "QuoAn", stars = 0, a1t = "8", a1p = 100)
        assertTrue(RowCluster.sameByFields(a, b))
        assertEquals(1, RowCluster.group(listOf(obs("f1", 0, a), obs("f2", 1, b))).size)
    }
}
