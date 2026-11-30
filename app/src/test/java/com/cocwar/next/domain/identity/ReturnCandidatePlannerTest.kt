package com.cocwar.next.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReturnCandidatePlannerTest {

    @Test
    fun exact_canonical_name_suggests_left_member() {
        val result = ReturnCandidatePlanner.suggest(
            "余味",
            listOf(
                ReturnCandidateProfile(1, "余味", inRoster = false),
                ReturnCandidateProfile(2, "余味", inRoster = true),
            ),
        )
        assertEquals(listOf(1L), result.map { it.memberId })
        assertEquals(1.0, result.single().similarity, 0.0)
    }

    @Test
    fun alias_match_is_suggested() {
        val result = ReturnCandidatePlanner.suggest(
            "余味1",
            listOf(ReturnCandidateProfile(7, "余味", aliases = listOf("余味1"), inRoster = false)),
        )
        assertEquals(7L, result.single().memberId)
        assertEquals("余味1", result.single().matchedName)
    }

    @Test
    fun fuzzy_left_member_is_suggested_but_below_threshold_ignored() {
        val result = ReturnCandidatePlanner.suggest(
            "妄司递",
            listOf(
                ReturnCandidateProfile(3, "妄司逸", inRoster = false),
                ReturnCandidateProfile(4, "完全不同", inRoster = false),
            ),
        )
        assertEquals(3L, result.single().memberId)
        assertTrue(result.single().similarity >= ReturnCandidatePlanner.MIN_SIMILARITY)
    }

    @Test
    fun in_roster_and_used_members_are_excluded() {
        val result = ReturnCandidatePlanner.suggest(
            "余味",
            listOf(
                ReturnCandidateProfile(1, "余味", inRoster = true),
                ReturnCandidateProfile(2, "余味", inRoster = false),
            ),
            usedMemberIds = setOf(2L),
        )
        assertTrue(result.isEmpty())
    }
}
