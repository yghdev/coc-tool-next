package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 花名册判重：名次 + 近期增援 + 近期收到，三项里有两项一致即为同一人。
 *
 * 为什么不用名字：名字正是会读错的字段（GuoAn / QuoAn）。名次会缺失、职位只有四种，
 * 都撑不起判重；两个捐赠数字是独立的，撞上的概率极低。
 */
class RosterFieldMatchTest {

    @Test
    fun misreadNameWithSameDonationsMerges() {
        val a = RosterLine(5, "GuoAn", "", "f1#0", donated = 0, received = 163, order = 0)
        val b = RosterLine(5, "QuoAn", "", "f2#0", donated = 0, received = 163, order = 1)
        assertTrue(RosterMerge.sameByFields(a, b), "名次 + 两个捐赠数一致应判为同一人")
        assertEquals(1, RosterMerge.merge(listOf(a, b)).size, "名字读错不得产生重复成员")
    }

    @Test
    fun oneFieldIsNotEnough() {
        // 只有名次一致，捐赠数不同：不同成员。
        val a = RosterLine(5, "甲", "", "f1#0", donated = 30, received = 228, order = 0)
        val b = RosterLine(5, "乙", "", "f2#0", donated = 4340, received = 3143, order = 1)
        assertFalse(RosterMerge.sameByFields(a, b))
        assertEquals(2, RosterMerge.merge(listOf(a, b)).size)
    }

    @Test
    fun donationsAloneCanMatchWithoutRank() {
        // 名次都没读到，但两个捐赠数一致 —— 仍是同一人。
        val a = RosterLine(-1, "X", "", "f1#0", donated = 41, received = 4669, order = 0)
        val b = RosterLine(-1, "Y", "", "f2#0", donated = 41, received = 4669, order = 1)
        assertTrue(RosterMerge.sameByFields(a, b))
    }

    @Test
    fun zeroDonationsAreNotEvidence() {
        // 真机复现：大量成员两列都是 0，若把 0==0 算成两票，名次 8/10/31 三条不同成员会被并成一条。
        val a = RosterLine(8, "孑然一身", "", "f1#0", donated = 0, received = 0, order = 0)
        val b = RosterLine(10, "牛。", "", "f2#0", donated = 0, received = 0, order = 1)
        assertFalse(RosterMerge.sameByFields(a, b), "0 不是判据")
        assertEquals(2, RosterMerge.merge(listOf(a, b)).size)

        // 名次相同 + 两列都是 0：只有名次一票，仍不足以合并。
        val c = RosterLine(8, "甲", "", "f3#0", donated = 0, received = 0, order = 2)
        assertFalse(RosterMerge.sameByFields(a, c), "只有名次一票")

        // 没读到（null）同样不是证据。
        val unknown = RosterLine(8, "乙", "", "f4#0", donated = null, received = null, order = 3)
        assertFalse(RosterMerge.sameByFields(a, unknown))
    }

    @Test
    fun nonzeroDonationsCanCarryTheMatch() {
        // 两列都有非零数字且一致 —— 即使名次没读到也判为同一人。
        val a = RosterLine(-1, "X", "", "f1#0", donated = 41, received = 4669, order = 0)
        val b = RosterLine(-1, "Y", "", "f2#0", donated = 41, received = 4669, order = 1)
        assertTrue(RosterMerge.sameByFields(a, b))
    }

    @Test
    fun sameFrameRowsNeverMerge() {
        val a = RosterLine(5, "GuoAn", "", "f1#0", donated = 0, received = 163, order = 0)
        val b = RosterLine(5, "GuoAn", "", "f1#1", donated = 0, received = 163, order = 1)
        assertEquals(2, RosterMerge.merge(listOf(a, b)).size, "同帧两条必是不同成员")
    }
}
