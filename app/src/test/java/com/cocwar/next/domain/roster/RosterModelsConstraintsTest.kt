package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花名册领域模型的 init 约束与派生字段（配合 FR-6.2 / 6.4 / 6.8）。
 *
 * 计划对象被 UI 直接渲染，非法值必须在构造时就失败，不能流入预览/写库。
 */
class RosterModelsConstraintsTest {

    @Test
    fun `RosterAddTarget 名字非空且已有身份id必须为正`() {
        assertEquals(null, RosterAddTarget("张三").existingMemberId)
        assertEquals(5L, RosterAddTarget("张三", existingMemberId = 5L).existingMemberId)

        assertThrows(IllegalArgumentException::class.java) { RosterAddTarget(" ") }
        assertThrows(IllegalArgumentException::class.java) { RosterAddTarget("张三", existingMemberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { RosterAddTarget("张三", existingMemberId = -1L) }
    }

    @Test
    fun `RosterAddPlan 净增人数等于目标条数`() {
        val plan = RosterAddPlan(
            targets = listOf(RosterAddTarget("甲"), RosterAddTarget("乙", 2L)),
            alreadyInRoster = listOf("丙"),
        )

        assertEquals(2, plan.netNewCount)
        assertEquals(listOf("丙"), plan.alreadyInRoster)
    }

    @Test
    fun `RosterBatchEntry 名字不能为空`() {
        assertThrows(IllegalArgumentException::class.java) { RosterBatchEntry("") }
        assertThrows(IllegalArgumentException::class.java) { RosterBatchEntry("  ") }
        assertEquals(Role.MEMBER, RosterBatchEntry("张三").role)
    }

    @Test
    fun `RosterBatchParseResult 默认字段为空列表`() {
        val result = RosterBatchParseResult(entries = listOf(RosterBatchEntry("张三")))

        assertEquals(listOf(RosterBatchEntry("张三")), result.entries)
        assertEquals(emptyList<String>(), result.warnings)
        assertEquals(emptyList<String>(), result.errors)
    }

    @Test
    fun `RosterRemovedSnapshot 字段约束`() {
        val snapshot = RosterRemovedSnapshot(
            memberId = 1L,
            memberName = "张三",
            role = Role.ELDER,
            joinedAt = ROSTER_TEST_TIME,
            sortOrder = 1024,
        )
        assertEquals(1024, snapshot.sortOrder)

        assertThrows(IllegalArgumentException::class.java) {
            RosterRemovedSnapshot(0L, "张三", Role.MEMBER, null, 1024)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RosterRemovedSnapshot(1L, " ", Role.MEMBER, null, 1024)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RosterRemovedSnapshot(1L, "张三", Role.MEMBER, null, -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RosterRemovedSnapshot(1L, "张三", Role.MEMBER, 0L, 1024)
        }
    }

    @Test
    fun `RosterReplacePlan totalAfter 等于新增加变更加无变化`() {
        val roster = listOf(testRosterMember(1, "甲"), testRosterMember(2, "乙"))
        val plan = RosterReplacePlan(
            toAdd = listOf(testEntry("丙")),
            roleChanges = listOf(RosterRoleChange(roster[1].member, Role.MEMBER, Role.ELDER)),
            toRemove = listOf(roster[0]),
            unchanged = emptyList(),
            newMemberNames = listOf("丙"),
        )

        assertEquals(2, plan.totalAfter)
    }

    @Test
    fun `加人计划输出满足模型约束`() {
        val outcome = RosterAddPlanner.plan("张三\n李四", emptyList(), emptyList())

        val plan = (outcome as RosterAddOutcome.Ready).plan
        plan.targets.forEach { target ->
            assertEquals(target.name, target.name.trim())
            assertEquals(null, target.existingMemberId)
        }
        assertEquals(2, plan.netNewCount)
    }

    @Test
    fun `批量替换计划输出满足模型约束`() {
        val roster = listOf(testRosterMember(1, "甲", role = Role.LEADER))
        val parsed = testParsed(entries = listOf(testEntry("甲", Role.LEADER), testEntry("乙", Role.MEMBER)))

        val plan = (RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster) as RosterReplaceOutcome.Ready).plan

        plan.toAdd.forEach { entry -> assertEquals(entry.name, entry.name.trim()) }
        plan.roleChanges.forEach { change -> assertTrue(change.member.id > 0L) }
        assertEquals(2, plan.totalAfter)
    }
}
