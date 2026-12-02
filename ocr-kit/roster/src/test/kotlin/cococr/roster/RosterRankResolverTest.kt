package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals

/** 名次只来自截图 OCR，缺行时绝不用行号顶替（PRD FR-6.11）。 */
class RosterRankResolverTest {

    private fun line(rank: Int, name: String, source: String) =
        RosterLine(rank, name, "", source, rankFromOcr = rank > 0)

    @Test
    fun fillsGapFromFrameOffset() {
        val rows = listOf(
            line(5, "甲", "f1#0"),
            line(-1, "乙", "f1#1"),
            line(7, "丙", "f1#2"),
        )
        assertEquals(listOf(5, 6, 7), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun singleAnchorNeverInfers() {
        // 只有一个锚点时中间可能有整行没被检出，外推会把名次全部错开。
        val rows = listOf(
            line(5, "甲", "f1#0"),
            line(-1, "乙", "f1#1"),
            line(-1, "丙", "f1#2"),
        )
        assertEquals(listOf(5, -1, -1), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun isolatedWrongReadIsCorrected() {
        // 在线绿点盖住徽章时 OCR 会编数字（实测 4 → 31）：帧内常数 5 由其余行支撑，
        // 孤立的 31 必须被纠正回 6，否则同帧出现重复名次、真名次消失。
        val rows = listOf(
            line(5, "甲", "f1#0"),
            line(31, "乙", "f1#1"),
            line(7, "丙", "f1#2"),
        )
        assertEquals(listOf(5, 6, 7), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun groupedSecondOffsetIsNotRewritten() {
        // 后半段整体偏移 = 帧内真的漏了行；此时前半段的常数不该把后半段改回去。
        val rows = listOf(
            line(5, "甲", "f1#0"),
            line(6, "乙", "f1#1"),
            line(9, "丙", "f1#2"),
            line(10, "丁", "f1#3"),
        )
        assertEquals(listOf(5, 6, 9, 10), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun neverFallsBackToRowIndex() {
        // 帧内没有任何名次时，行号 0/1/2 绝不能变成名次 1/2/3。
        val rows = listOf(
            line(-1, "甲", "f1#0"),
            line(-1, "乙", "f1#1"),
        )
        assertEquals(listOf(-1, -1), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun differentFramesAreResolvedIndependently() {
        val rows = listOf(
            line(10, "甲", "f1#0"),
            line(-1, "乙", "f1#1"),
            line(12, "丙", "f1#2"),
            line(30, "丁", "f2#0"),
            line(-1, "戊", "f2#1"),
            line(32, "己", "f2#2"),
        )
        assertEquals(listOf(10, 11, 12, 30, 31, 32), RosterRankResolver.resolve(rows).map { it.rank })
    }

    @Test
    fun linesWithoutFrameSourceAreLeftAlone() {
        val rows = listOf(line(-1, "甲", ""), line(7, "乙", ""))
        assertEquals(listOf(-1, 7), RosterRankResolver.resolve(rows).map { it.rank })
    }
}
