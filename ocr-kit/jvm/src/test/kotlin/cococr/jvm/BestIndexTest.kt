package cococr.jvm

import cococr.OcrRow
import cococr.Pipeline
import kotlin.test.Test
import kotlin.test.assertEquals

/** 溯源条带必须取自「实际保留的那一条」观测（PRD FR-7.7）。 */
class BestIndexTest {

    private fun row(rank: Int, name: String, source: String, issues: List<String> = emptyList()) =
        OcrRow(rank = rank, name = name, source = source, issues = issues.toMutableList())

    @Test
    fun picksTheSameCandidateMergeRankKeeps() {
        // 两条观测：前者来自更后一帧（偏好更高），后者字段更全。
        val a = row(6, "甲", "f2")
        val b = row(6, "甲", "f1", listOf("NAME_EMPTY"))
        val cands = listOf(b, a)
        val preference = { r: OcrRow -> if (r.source == "f2") 2000 else 1000 }
        assertEquals(1, Pipeline.bestIndex(cands, preference), "应选中来自 f2 的那条")
        assertEquals("f2", cands[Pipeline.bestIndex(cands, preference)].source)
        assertEquals("f2", Pipeline.mergeRank(cands, preference).row.source)
    }

    @Test
    fun singleCandidateIsItsOwnIndex() {
        assertEquals(0, Pipeline.bestIndex(listOf(row(1, "甲", "f1")), null))
    }

    @Test
    fun noPreferencePrefersFewerIssues() {
        val clean = row(2, "乙", "f2")
        val dirty = row(2, "乙", "f1", listOf("RANK_GAP", "NO_LABEL"))
        assertEquals(1, Pipeline.bestIndex(listOf(dirty, clean), null))
    }
}
