package com.cocwar.next.domain.rule.stars

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 有效贡献星数（PRD 6.12）：
 * 六组手算样例逐条断言，外加 RL-14 的「Σ rawStars ≠ 有效贡献」反向断言与边界。
 */
class EffectiveStarsCalculatorTest {

    private val memberA = 101L
    private val memberB = 202L

    // ---------- PRD 6.12 六组手算样例 ----------

    /** 样例 1：首次攻击拿满 3 星 ⇒ 有效贡献 3。 */
    @Test
    fun `样例1 首次攻击拿满三星`() {
        val attacks = listOf(AttackOnTarget(memberA, targetId = 1, rawStars = 3))

        assertEquals(listOf(3), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 3), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 样例 2：后续攻击更高 ⇒ 第 1 刀 1；第 2 刀 2（3−1）。 */
    @Test
    fun `样例2 后续攻击更高`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 1),
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
        )

        assertEquals(listOf(1, 2), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 3), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 样例 3：后续攻击相同 ⇒ 第 1 刀 2；第 2 刀 0（2−2）；补刀不产生新星。 */
    @Test
    fun `样例3 后续攻击相同`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 2),
            AttackOnTarget(memberA, targetId = 1, rawStars = 2),
        )

        assertEquals(listOf(2, 0), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 2), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 样例 4：后续攻击更低 ⇒ 第 1 刀 3；第 2 刀 0（max(0, 1−3)）。 */
    @Test
    fun `样例4 后续攻击更低`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
            AttackOnTarget(memberA, targetId = 1, rawStars = 1),
        )

        assertEquals(listOf(3, 0), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 3), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 样例 5：多成员重复打同一目标 ⇒ A=3（2+1）；B=3（1+2）；合计 6，不是 12。 */
    @Test
    fun `样例5 多成员重复打同一目标`() {
        // 时间序：A 打 T1 得 2 → A 打 T2 得 1 → B 打 T1 得 3 → B 打 T2 得 3。
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 2),
            AttackOnTarget(memberA, targetId = 2, rawStars = 1),
            AttackOnTarget(memberB, targetId = 1, rawStars = 3),
            AttackOnTarget(memberB, targetId = 2, rawStars = 3),
        )

        assertEquals(listOf(2, 1, 1, 2), EffectiveStarsCalculator.contributionsInOrder(attacks))
        val byMember = EffectiveStarsCalculator.memberContributionsInOrder(attacks)
        assertEquals(3, byMember.getValue(memberA))
        assertEquals(3, byMember.getValue(memberB))
        assertEquals(6, byMember.values.sum())
    }

    /**
     * RL-14 反向断言（PRD 6.12 附加断言）：
     * 样例 5 中 Σ rawStars = 2+1+3+3 = 9，而有效贡献合计 = 6。
     * 谁把成员总星数写成「各次进攻星数之和」，这条立刻红。
     */
    @Test
    fun `RL-14 把rawStars直接求和不等于有效贡献`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 2),
            AttackOnTarget(memberA, targetId = 2, rawStars = 1),
            AttackOnTarget(memberB, targetId = 1, rawStars = 3),
            AttackOnTarget(memberB, targetId = 2, rawStars = 3),
        )

        val rawStarsSum = attacks.sumOf { it.rawStars }
        val effectiveTotal = EffectiveStarsCalculator.contributionsInOrder(attacks).sum()

        assertEquals(9, rawStarsSum)
        assertEquals(6, effectiveTotal)
        assertNotEquals(
            "若把 rawStars 直接求和会得到 9，但游戏显示的有效贡献是 6（PRD 6.12 / RL-14）",
            rawStarsSum,
            effectiveTotal,
        )
        assertTrue("原始攻击星数不参与求和，禁止用于成员总星数", rawStarsSum != effectiveTotal)
    }

    /** 样例 6：同一成员打多个不同目标 ⇒ A=6（3+1+2）。 */
    @Test
    fun `样例6 同一成员打多个不同目标`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
            AttackOnTarget(memberA, targetId = 2, rawStars = 1),
            AttackOnTarget(memberA, targetId = 3, rawStars = 2),
        )

        assertEquals(listOf(3, 1, 2), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 6), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    // ---------- 边界 ----------

    /** 0 星不占用「历史最高」，之后拿星仍是有效贡献。 */
    @Test
    fun `0星攻击不占用历史最高星`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 0),
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
        )

        assertEquals(listOf(0, 3), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 3), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
        assertEquals(0, EffectiveStarsCalculator.effectiveContribution(rawStars = 0, previousBestStars = 3))
    }

    /** 同一目标反复补刀：只有第一次涨星，之后都不产生新星。 */
    @Test
    fun `重复打同一目标只按历史最高补差`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 7, rawStars = 1),
            AttackOnTarget(memberA, targetId = 7, rawStars = 1),
            AttackOnTarget(memberA, targetId = 7, rawStars = 2),
            AttackOnTarget(memberA, targetId = 7, rawStars = 2),
        )

        assertEquals(listOf(1, 0, 1, 0), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 2), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 多目标交错时，历史最高星按目标各自维护。 */
    @Test
    fun `多目标交错时历史最高按目标隔离`() {
        val attacks = listOf(
            AttackOnTarget(memberA, targetId = 1, rawStars = 1),
            AttackOnTarget(memberA, targetId = 2, rawStars = 3),
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
        )

        assertEquals(listOf(1, 3, 2), EffectiveStarsCalculator.contributionsInOrder(attacks))
        assertEquals(mapOf(memberA to 6), EffectiveStarsCalculator.memberContributionsInOrder(attacks))
    }

    /** 聚合 Map 保持成员首次出现的顺序（便于对账展示）。 */
    @Test
    fun `成员聚合保持首次出现顺序`() {
        val attacks = listOf(
            AttackOnTarget(memberB, targetId = 1, rawStars = 1),
            AttackOnTarget(memberA, targetId = 1, rawStars = 3),
            AttackOnTarget(memberB, targetId = 2, rawStars = 2),
        )

        val byMember = EffectiveStarsCalculator.memberContributionsInOrder(attacks)
        assertEquals(listOf(memberB, memberA), byMember.keys.toList())
        // B：T1 第 1 刀 1 星 → 1，T2 第 1 刀 2 星 → 2，合计 3。
        assertEquals(3, byMember.getValue(memberB))
        // A：T1 已有 1 星，打 3 星只补差 2。
        assertEquals(2, byMember.getValue(memberA))
    }

    @Test
    fun `空进攻列表返回空结果`() {
        assertEquals(emptyList<Int>(), EffectiveStarsCalculator.contributionsInOrder(emptyList()))
        assertEquals(emptyMap<Long, Int>(), EffectiveStarsCalculator.memberContributionsInOrder(emptyList()))
    }

    @Test
    fun `单次贡献入参越界抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            EffectiveStarsCalculator.effectiveContribution(rawStars = 4, previousBestStars = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EffectiveStarsCalculator.effectiveContribution(rawStars = -1, previousBestStars = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EffectiveStarsCalculator.effectiveContribution(rawStars = 3, previousBestStars = 4)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EffectiveStarsCalculator.effectiveContribution(rawStars = 3, previousBestStars = -1)
        }
    }

    @Test
    fun `进攻输入构造时校验字段`() {
        assertThrows(IllegalArgumentException::class.java) { AttackOnTarget(0L, 1, 3) }
        assertThrows(IllegalArgumentException::class.java) { AttackOnTarget(memberA, 0, 3) }
        assertThrows(IllegalArgumentException::class.java) { AttackOnTarget(memberA, 1, 4) }
        assertThrows(IllegalArgumentException::class.java) { AttackOnTarget(memberA, 1, -1) }
    }
}
