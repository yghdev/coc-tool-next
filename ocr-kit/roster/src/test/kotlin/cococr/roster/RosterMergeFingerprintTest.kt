package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals

class RosterMergeFingerprintTest {

    private val fpA = 0x1234567890ABCDEFL
    private val fpB = -0x0123456789ABCDEFL

    @Test
    fun same_row_across_frames_merges() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "余味", "成员", "f1#0", order = 0, fingerprint = fpA),
                RosterLine(-1, "余味", "成员", "f2#2", order = 6, fingerprint = fpA xor 0x3L),
            ),
        )
        assertEquals(1, merged.size)
    }

    @Test
    fun different_names_never_merge_even_with_same_fingerprint() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "余味", "成员", "f1#0", order = 0, fingerprint = fpA),
                RosterLine(-1, "张三", "成员", "f2#2", order = 6, fingerprint = fpA),
            ),
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun same_name_same_frame_never_merges() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "余味", "成员", "f1#0", order = 0, fingerprint = fpA),
                RosterLine(-1, "余味", "成员", "f1#1", order = 1, fingerprint = fpA),
            ),
        )
        assertEquals(2, merged.size)
    }

    @Test
    fun same_name_different_fingerprint_is_two_people() {
        val merged = RosterMerge.merge(
            listOf(
                RosterLine(-1, "余味", "成员", "f1#0", order = 0, fingerprint = fpA),
                RosterLine(-1, "余味", "成员", "f2#2", order = 6, fingerprint = fpB),
            ),
        )
        assertEquals(2, merged.size)
    }
}
