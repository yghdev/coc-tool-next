package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals

class RosterMergeTest {

    @Test
    fun `不同名字即使同序号也不合并`() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(1, "落霞", "长老", "a", order = 0),
                RosterLine(1, "落霞", "长老", "b", order = 1),
                RosterLine(1, "落霜", "", "c", order = 2),
                RosterLine(2, "淡定", "成员", "a", order = 3),
            ),
        )
        assertEquals(3, merged.size)
        assertEquals("落霞", merged[0].name)
        assertEquals("长老", merged[0].role)
        assertEquals("落霜", merged[1].name)
        assertEquals(1, merged[1].rank)
        assertEquals("淡定", merged[2].name)
    }

    @Test
    fun `序号缺失时按名字去重且不丢行`() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "甲", "", "a", order = 0),
                RosterLine(-1, "甲", "长老", "b", order = 1),
                RosterLine(-1, "乙", "成员", "c", order = 2),
            ),
        )
        assertEquals(2, merged.size)
        assertEquals("甲", merged[0].name)
        assertEquals("长老", merged[0].role)
        assertEquals(-1, merged[0].rank)
        assertEquals(0, merged[0].order)
        assertEquals("乙", merged[1].name)
    }

    @Test
    fun `同名不同人按行指纹分开`() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "同名", "", "a", order = 0, fingerprint = 0x00FF00FF00FF00FFL),
                RosterLine(-1, "同名", "", "b", order = 1, fingerprint = -1L xor 0x00FF00FF00FF00FFL),
            ),
        )
        assertEquals(2, merged.size)
        assertEquals("a,b", merged.map { it.source }.sorted().joinToString(","))
    }

    @Test
    fun `名字 OCR 变体归一为已知花名册身份`() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "妄司逸", "", "a", order = 0),
                RosterLine(-1, "妄司递", "首领", "b", order = 1),
            ),
            knownNames = listOf("妄司逸", "海阔天空"),
        )
        assertEquals(1, merged.size)
        assertEquals("妄司逸", merged[0].name)
        assertEquals("首领", merged[0].role)
    }

    @Test
    fun `同一人的跨帧指纹相近时合并并保留职位`() {
        val fp = 0x123456789ABCDEF0L
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "甲", "", "a", order = 0, fingerprint = fp),
                RosterLine(-1, "甲", "长老", "b", order = 1, fingerprint = fp xor 0x3L),
            ),
        )
        assertEquals(1, merged.size)
        assertEquals("长老", merged[0].role)
        assertEquals(fp xor 0x3L, merged[0].fingerprint)
    }
}
