package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花名册排序 / 筛选（PRD FR-6.1）：职位等级 → sortOrder → memberId；名字大小写不敏感子串。
 */
class RosterOrderingTest {

    private fun roster(): List<RosterMember> = listOf(
        testRosterMember(4, name = "普通B", role = Role.MEMBER, sortOrder = 1024),
        testRosterMember(3, name = "长老", role = Role.ELDER, sortOrder = 3072),
        testRosterMember(1, name = "首领", role = Role.LEADER, sortOrder = 2048),
        testRosterMember(2, name = "副首领", role = Role.CO_LEADER, sortOrder = 4096),
        testRosterMember(5, name = "普通A", role = Role.MEMBER, sortOrder = 512),
    )

    @Test
    fun `职位等级排序为 首领 副首领 长老 成员`() {
        val ordered = RosterOrdering.sorted(roster())

        // member 同级按 sortOrder：5 号（512）在 4 号（1024）之前。
        assertEquals(listOf(1L, 2L, 3L, 5L, 4L), ordered.map { it.member.id })
        assertEquals(
            listOf(Role.LEADER, Role.CO_LEADER, Role.ELDER, Role.MEMBER, Role.MEMBER),
            ordered.map { it.entry.role },
        )
    }

    @Test
    fun `同级按sortOrder升序`() {
        val ordered = RosterOrdering.sorted(roster())

        // 同为 member：sortOrder 512（5 号）在 1024（4 号）之前。
        assertEquals(listOf(5L, 4L), ordered.takeLast(2).map { it.member.id })
    }

    @Test
    fun `完全并列时按memberId稳定`() {
        val tied = listOf(
            testRosterMember(9, name = "B", role = Role.MEMBER, sortOrder = 1024),
            testRosterMember(7, name = "A", role = Role.MEMBER, sortOrder = 1024),
            testRosterMember(8, name = "C", role = Role.MEMBER, sortOrder = 1024),
        )

        assertEquals(listOf(7L, 8L, 9L), RosterOrdering.sorted(tied).map { it.member.id })
    }

    @Test
    fun `排序不修改入参`() {
        val input = roster()
        val before = input.map { it.member.id }

        RosterOrdering.sorted(input)

        assertEquals(before, input.map { it.member.id })
    }

    @Test
    fun `空白query返回全部并按展示顺序`() {
        val ordered = RosterOrdering.sorted(roster())

        assertEquals(ordered.map { it.member.id }, RosterOrdering.visible(roster(), "").map { it.member.id })
        assertEquals(ordered.map { it.member.id }, RosterOrdering.visible(roster(), "   ").map { it.member.id })
    }

    @Test
    fun `筛选按canonicalName不区分大小写`() {
        val roster = listOf(
            testRosterMember(1, name = "Alpha"),
            testRosterMember(2, name = "beta"),
            testRosterMember(3, name = "ALPHABET"),
        )

        assertEquals(
            listOf(1L, 3L),
            RosterOrdering.visible(roster, "alph").map { it.member.id },
        )
        assertEquals(
            listOf(1L, 3L),
            RosterOrdering.visible(roster, "ALPH").map { it.member.id },
        )
        assertEquals(
            listOf(2L),
            RosterOrdering.visible(roster, "Beta").map { it.member.id },
        )
    }

    @Test
    fun `筛选中文子串`() {
        val roster = listOf(
            testRosterMember(1, name = "余味1"),
            testRosterMember(2, name = "余味2"),
            testRosterMember(3, name = "张三"),
        )

        assertEquals(
            listOf(1L, 2L),
            RosterOrdering.visible(roster, "余味").map { it.member.id },
        )
    }

    @Test
    fun `筛选结果为空时返回空列表`() {
        assertTrue(RosterOrdering.visible(roster(), "不存在").isEmpty())
    }

    @Test
    fun `筛选query首尾空白被忽略`() {
        val roster = listOf(testRosterMember(1, name = "张三"))

        assertEquals(listOf(1L), RosterOrdering.visible(roster, " 张三 ").map { it.member.id })
    }

    @Test
    fun `筛选结果保持排序后的顺序`() {
        val roster = listOf(
            testRosterMember(2, name = "战士B", role = Role.MEMBER, sortOrder = 1024),
            testRosterMember(1, name = "战士A", role = Role.LEADER, sortOrder = 2048),
        )

        val visible = RosterOrdering.visible(roster, "战士")

        assertEquals(listOf(1L, 2L), visible.map { it.member.id })
    }
}
