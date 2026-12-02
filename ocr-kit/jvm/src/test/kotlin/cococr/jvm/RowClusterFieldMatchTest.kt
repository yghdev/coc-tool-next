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
 * 名字读错时的兜底判重（真机案例：同一行在两帧里被读成 GuoAn / QuoAn，导出多出一行）。
 *
 * 判据是「名次 / 星数 / 两次进攻」里有两项及以上一致；名字不参与这一层，
 * 因为名字正是会读错的那个字段。
 */
class RowClusterFieldMatchTest {

    private fun row(
        rank: Int,
        name: String,
        stars: Int = -1,
        a1t: String = "",
        a1p: Int? = null,
        a1u: Boolean = false,
        a2t: String = "",
        a2p: Int? = null,
        a2u: Boolean = false,
    ) = OcrRow(
        rank = rank,
        name = name,
        stars = stars,
        a1t = a1t,
        a1p = a1p,
        a1u = a1u,
        a2t = a2t,
        a2p = a2p,
        a2u = a2u,
    )

    private fun obs(frame: String, order: Int, row: OcrRow): RowObservation = RowObservation(
        frame = frame,
        frameOrder = order,
        stripIndex = row.rank,
        signature = FloatArray(32 * 16),
        row = row,
        strip = JvmImage(BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB)),
    )

    @Test
    fun misreadNameWithSameNumbersMerges() {
        // 真机复现：GuoAn 被读成 QuoAn，其余字段一致（名次 5、0 星、两次未使用）。
        val a = row(5, "GuoAn", stars = 0)
        val b = row(5, "QuoAn", stars = 0)
        assertTrue(RowCluster.sameByFields(a, b), "名次 + 星数一致应判为同一行")
        val groups = RowCluster.group(listOf(obs("f1", 0, a), obs("f2", 1, b)))
        assertEquals(1, groups.size, "名字读错不得导出重复行")
    }

    @Test
    fun differentMembersWithDifferentNumbersStayApart() {
        // 同一名次但星数与进攻都不同：是两个不同成员，绝不能合并。
        val a = row(7, "甲", stars = 5, a1t = "7", a1p = 100)
        val b = row(7, "乙", stars = 2, a1t = "9", a1p = 88)
        assertFalse(RowCluster.sameByFields(a, b))
        val groups = RowCluster.group(listOf(obs("f1", 0, a), obs("f2", 1, b)))
        assertEquals(2, groups.size)
    }

    @Test
    fun attacksAloneAreNotEnough() {
        // 名次与星数都没读到，只靠两次进攻一致 —— 不足以合并：
        // 同一场里多人打同一个对手、打出同样的摧毁率并不罕见。
        val a = row(0, "X", a1t = "12", a1p = 100, a2t = "3", a2p = 73)
        val b = row(0, "Y", a1t = "12", a1p = 100, a2t = "3", a2p = 73)
        assertFalse(RowCluster.sameByFields(a, b))
    }

    @Test
    fun attackAgreementOnTopOfRankStillMerges() {
        // 名次一致（强票）+ 一次进攻一致 —— 同一条行被读成两个名字。
        val a = row(12, "醉梦天下", stars = 6, a1t = "12", a1p = 100, a2t = "11", a2p = 100)
        val b = row(12, "醉梦天下1", stars = 6, a1t = "12", a1p = 100, a2t = "11", a2p = 100)
        assertTrue(RowCluster.sameByFields(a, b))
    }

    @Test
    fun singleFieldMatchIsNotEnough() {
        // 只撞名次：不足以合并（同一名次上可能真有两个成员）。
        val a = row(9, "甲", stars = 6, a1t = "1", a1p = 100)
        val b = row(9, "乙", stars = 0)
        assertFalse(RowCluster.sameByFields(a, b))
    }

    @Test
    fun unusedAttacksNeverCountAsVotes() {
        // 「两边都未使用」不是判据：一场战报里十几行都是未使用，算票会把它们两两合并。
        val a = row(16, "荟萃", stars = 0, a1u = true, a2u = true)
        val b = row(17, "荟萃2", stars = 0, a1u = true, a2u = true)
        assertFalse(RowCluster.sameByFields(a, b), "只有星数一致（未使用不算票），不足以合并")
    }

    @Test
    fun sameRankAndStarsAreEnough() {
        // 名次 + 星数一致即可（0 星未使用的真实行也靠这两票合并）。
        val a = row(16, "荟萃", stars = 0, a1u = true, a2u = true)
        val b = row(16, "荟萃2", stars = 0, a1u = true, a2u = true)
        assertTrue(RowCluster.sameByFields(a, b))
    }
}
