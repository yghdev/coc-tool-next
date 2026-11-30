package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手动加人计划（PRD FR-6.2）：trim / 去重 / 复用身份 / 已在册 / 净增 50 边界。
 */
class RosterAddPlannerTest {

    @Test
    fun `空文本返回空结果`() {
        val outcome = RosterAddPlanner.plan("", emptyList(), emptyList())

        assertEquals(RosterAddOutcome.Empty(), outcome)
    }

    @Test
    fun `只有空白与空行返回空结果`() {
        val outcome = RosterAddPlanner.plan("  \n\n\t\r\n", emptyList(), emptyList())

        assertEquals(RosterAddOutcome.Empty(), outcome)
    }

    @Test
    fun `无已有身份的名字标记为需要新建`() {
        val targets = testAddTargets(RosterAddPlanner.plan("张三\n李四", emptyList(), emptyList()))

        assertEquals(listOf("张三", "李四"), targets.map { it.name })
        assertTrue(targets.all { it.existingMemberId == null })
    }

    @Test
    fun `已有Member但不在册时复用身份`() {
        val members = listOf(testMember(7, "张三"))
        val outcome = RosterAddPlanner.plan("张三", members, emptyList())

        val target = testAddTargets(outcome).single()
        assertEquals("张三", target.name)
        assertEquals(7L, target.existingMemberId)
    }

    @Test
    fun `已在册的名字不重复添加并单独列出`() {
        val roster = listOf(testRosterMember(7, "张三", role = Role.ELDER))
        val outcome = RosterAddPlanner.plan("张三", roster.map { it.member }, roster)

        assertEquals(RosterAddOutcome.Empty(listOf("张三")), outcome)
    }

    @Test
    fun `混合输入区分已在册与净增`() {
        val roster = listOf(testRosterMember(7, "张三"))
        val members = listOf(testMember(7, "张三"), testMember(8, "李四"))
        val outcome = RosterAddPlanner.plan("张三\n李四\n王五", members, roster) as RosterAddOutcome.Ready

        assertEquals(listOf("张三"), outcome.plan.alreadyInRoster)
        assertEquals(listOf("李四", "王五"), outcome.plan.targets.map { it.name })
        assertEquals(8L, outcome.plan.targets[0].existingMemberId)
        assertNull(outcome.plan.targets[1].existingMemberId)
        assertEquals(2, outcome.plan.netNewCount)
    }

    @Test
    fun `同批重复行保留并各自形成目标`() {
        val targets = testAddTargets(RosterAddPlanner.plan("张三\n李四\n张三\n 李四 ", emptyList(), emptyList()))

        assertEquals(listOf("张三", "李四", "张三", "李四"), targets.map { it.name })
    }

    @Test
    fun `每行首尾空白被trim且BOM被剥离`() {
        val targets = testAddTargets(
            RosterAddPlanner.plan("\uFEFF  张三  \r\n \uFEFF 李四", emptyList(), emptyList()),
        )

        assertEquals(listOf("张三", "李四"), targets.map { it.name })
    }

    @Test
    fun `大小写不同的名字视为不同名字`() {
        // canonicalName 的匹配口径是精确匹配：大小写不同是两个人（不折叠大小写）。
        val members = listOf(testMember(7, "ABC"))
        val targets = testAddTargets(RosterAddPlanner.plan("abc", members, emptyList()))

        assertEquals("abc", targets.single().name)
        assertNull(targets.single().existingMemberId)
    }

    @Test
    fun `净增后恰好等于上限时允许`() {
        val roster = (1L..48L).map { testRosterMember(it) }

        val outcome = RosterAddPlanner.plan("新甲\n新乙", emptyList(), roster)

        assertTrue(outcome is RosterAddOutcome.Ready)
        assertEquals(2, (outcome as RosterAddOutcome.Ready).plan.netNewCount)
    }

    @Test
    fun `净增后超过上限时返回具体数字`() {
        val roster = (1L..48L).map { testRosterMember(it) }

        val outcome = RosterAddPlanner.plan("新甲\n新乙\n新丙", emptyList(), roster)

        assertEquals(
            RosterAddOutcome.LimitExceeded(limit = 50, currentCount = 48, netNewCount = 3),
            outcome,
        )
    }

    @Test
    fun `已在册的名字不计入净增上限`() {
        val roster = (1L..49L).map { testRosterMember(it) }
        val members = roster.map { it.member }

        // 49 在册 + 1 条已在册（不计数）+ 1 条净增 = 50，允许。
        val outcome = RosterAddPlanner.plan("成员10\n新人", members, roster)

        assertTrue(outcome is RosterAddOutcome.Ready)
        assertEquals(listOf("成员10"), (outcome as RosterAddOutcome.Ready).plan.alreadyInRoster)
        assertEquals(1, outcome.plan.netNewCount)
    }

    @Test
    fun `在册已满时任何净增都拒绝`() {
        val roster = (1L..50L).map { testRosterMember(it) }

        val outcome = RosterAddPlanner.plan("新人", emptyList(), roster)

        assertEquals(
            RosterAddOutcome.LimitExceeded(limit = 50, currentCount = 50, netNewCount = 1),
            outcome,
        )
    }

    @Test
    fun `支持自定义上限`() {
        val roster = (1L..2L).map { testRosterMember(it) }

        val outcome = RosterAddPlanner.plan("甲\n乙", emptyList(), roster, limit = 3)

        assertEquals(
            RosterAddOutcome.LimitExceeded(limit = 3, currentCount = 2, netNewCount = 2),
            outcome,
        )
    }

    @Test
    fun `负数上限抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            RosterAddPlanner.plan("张三", emptyList(), emptyList(), limit = -1)
        }
    }
}
