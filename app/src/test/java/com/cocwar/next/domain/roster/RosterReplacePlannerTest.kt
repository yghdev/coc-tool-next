package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批量更新（硬替换在册）差异规划（PRD FR-6.8）：
 * 四类互斥 / 空名单保护 / 50 上限 / errors 阻止 / 不删 Member。
 */
class RosterReplacePlannerTest {

    private fun ready(outcome: RosterReplaceOutcome): RosterReplacePlan =
        (outcome as RosterReplaceOutcome.Ready).plan

    @Test
    fun `解析有error时禁止确认`() {
        val parsed = testParsed(entries = listOf(testEntry("张三")), errors = listOf("第 1 行：已忽略无法解析的行"))

        val outcome = RosterReplacePlanner.plan(parsed, emptyList(), emptyList())

        assertEquals(RosterReplaceOutcome.Invalid(parsed.errors), outcome)
    }

    @Test
    fun `空名单不执行 即使当前花名册非空`() {
        val roster = listOf(testRosterMember(1, "张三"))

        val outcome = RosterReplacePlanner.plan(testParsed(), roster.map { it.member }, roster)

        assertEquals(RosterReplaceOutcome.Empty, outcome)
    }

    @Test
    fun `空名单与空花名册也不执行`() {
        assertEquals(RosterReplaceOutcome.Empty, RosterReplacePlanner.plan(testParsed(), emptyList(), emptyList()))
    }

    @Test
    fun `新名单超过上限返回TooMany且不进入差异计算`() {
        val entries = (1..51).map { testEntry("名$it") }

        val outcome = RosterReplacePlanner.plan(testParsed(entries = entries), emptyList(), emptyList())

        assertEquals(RosterReplaceOutcome.TooMany(limit = 50, total = 51), outcome)
    }

    @Test
    fun `恰好50人允许`() {
        val entries = (1..50).map { testEntry("名$it") }

        val outcome = RosterReplacePlanner.plan(testParsed(entries = entries), emptyList(), emptyList())

        assertTrue(outcome is RosterReplaceOutcome.Ready)
        assertEquals(50, ready(outcome).toAdd.size)
    }

    @Test
    fun `errors优先于TooMany与空名单`() {
        val entries = (1..60).map { testEntry("名$it") }
        val errors = listOf("第 2 行：已忽略无法解析的行")

        val outcome = RosterReplacePlanner.plan(testParsed(entries = entries, errors = errors), emptyList(), emptyList())

        assertEquals(RosterReplaceOutcome.Invalid(errors), outcome)
    }

    @Test
    fun `四类互斥且字段正确`() {
        val roster = listOf(
            testRosterMember(1, "甲", role = Role.LEADER),
            testRosterMember(2, "乙", role = Role.ELDER),
            testRosterMember(3, "丙", role = Role.MEMBER),
            testRosterMember(4, "丁", role = Role.ELDER),
        )
        val members = roster.map { it.member } + testMember(5, "戊")
        val parsed = testParsed(
            entries = listOf(
                testEntry("甲", Role.LEADER),      // 无变化
                testEntry("乙", Role.CO_LEADER),   // 职位变更
                testEntry("戊", Role.MEMBER),      // 复用已有 Member（不在册）
                testEntry("己", Role.ELDER),       // 需要新建 Member
            ),
            warnings = listOf("第 9 行：职位「长老级」无法识别，已按成员处理"),
        )

        val plan = ready(RosterReplacePlanner.plan(parsed, members, roster))

        assertEquals(listOf("戊", "己"), plan.toAdd.map { it.name })
        assertEquals(listOf("乙"), plan.roleChanges.map { it.member.canonicalName })
        assertEquals(Role.ELDER, plan.roleChanges.single().from)
        assertEquals(Role.CO_LEADER, plan.roleChanges.single().to)
        assertEquals(listOf("丙", "丁"), plan.toRemove.map { it.member.canonicalName })
        assertEquals(listOf("甲"), plan.unchanged.map { it.member.canonicalName })
        assertEquals(listOf("己"), plan.newMemberNames)
        assertEquals(parsed.warnings, plan.warnings)
        assertEquals(4, plan.totalAfter)
    }

    @Test
    fun `模糊名字只给建议不静默绑定`() {
        val roster = listOf(testRosterMember(1, "Alpha", role = Role.MEMBER))
        val parsed = testParsed(entries = listOf(testEntry("Alpa", Role.MEMBER)))

        val plan = ready(RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster))

        assertEquals(1, plan.toAdd.size)
        assertTrue(plan.toAdd.single().identitySuggestions.any { it.memberId == 1L })
        assertEquals(listOf("Alpa"), plan.newMemberNames)
        assertEquals(1, plan.toRemove.size)
    }

    @Test
    fun `四类互斥 每个在册成员只出现在一类`() {
        val roster = listOf(
            testRosterMember(1, "甲", role = Role.LEADER),
            testRosterMember(2, "乙", role = Role.ELDER),
            testRosterMember(3, "丙", role = Role.MEMBER),
        )
        val parsed = testParsed(
            entries = listOf(testEntry("甲", Role.LEADER), testEntry("乙", Role.MEMBER)),
        )

        val plan = ready(RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster))

        val idsByCategory = listOf(
            plan.unchanged.map { it.member.id },
            plan.roleChanges.map { it.member.id },
            plan.toRemove.map { it.member.id },
            plan.toAdd.mapNotNull { entry -> roster.firstOrNull { it.member.canonicalName == entry.name }?.member?.id },
        )
        assertEquals(1, idsByCategory[0].size)
        assertEquals(1, idsByCategory[1].size)
        assertEquals(1, idsByCategory[2].size)
        assertTrue(idsByCategory[3].isEmpty())
    }

    @Test
    fun `职位未变归入无变化而非职位变更`() {
        val roster = listOf(testRosterMember(1, "甲", role = Role.ELDER))
        val parsed = testParsed(entries = listOf(testEntry("甲", Role.ELDER)))

        val plan = ready(RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster))

        assertTrue(plan.roleChanges.isEmpty())
        assertEquals(1, plan.unchanged.size)
        assertEquals(1, plan.totalAfter)
    }

    @Test
    fun `已在册成员复用时不再进入newMemberNames`() {
        val roster = listOf(testRosterMember(1, "甲"))
        val members = roster.map { it.member }
        val parsed = testParsed(entries = listOf(testEntry("甲", Role.LEADER)))

        val plan = ready(RosterReplacePlanner.plan(parsed, members, roster))

        assertEquals(1, plan.roleChanges.size)
        assertTrue(plan.newMemberNames.isEmpty())
    }

    @Test
    fun `新名单未提及的在册成员全部移出 但Member保留`() {
        val roster = listOf(testRosterMember(1, "甲"), testRosterMember(2, "乙"))
        val parsed = testParsed(entries = listOf(testEntry("甲")))

        val plan = ready(RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster))

        assertEquals(listOf("乙"), plan.toRemove.map { it.member.canonicalName })
        // 移出快照只含在册记录，不删除 Member 身份（FR-6.8）。
        assertEquals(2L, plan.toRemove.single().member.id)
    }

    @Test
    fun `空花名册时新名单全部是新增`() {
        val members = listOf(testMember(5, "戊"))
        val parsed = testParsed(entries = listOf(testEntry("戊", Role.ELDER), testEntry("己")))

        val plan = ready(RosterReplacePlanner.plan(parsed, members, emptyList()))

        assertEquals(listOf("戊", "己"), plan.toAdd.map { it.name })
        assertEquals(5L, plan.toAdd[0].let { entry -> members.first { it.canonicalName == entry.name }.id })
        assertEquals(listOf("己"), plan.newMemberNames)
        assertTrue(plan.roleChanges.isEmpty())
        assertTrue(plan.toRemove.isEmpty())
        assertTrue(plan.unchanged.isEmpty())
    }

    @Test
    fun `仅靠花名册也能识别已有身份`() {
        // members 传空时，RosterMember 自带 Member，仍应能识别「甲」在册并判断职位变更。
        val roster = listOf(testRosterMember(1, "甲", role = Role.MEMBER))
        val parsed = testParsed(entries = listOf(testEntry("甲", Role.LEADER)))

        val plan = ready(RosterReplacePlanner.plan(parsed, emptyList(), roster))

        assertEquals(1, plan.roleChanges.size)
        assertEquals(1L, plan.roleChanges.single().member.id)
        assertTrue(plan.toAdd.isEmpty())
        assertTrue(plan.toRemove.isEmpty())
    }

    @Test
    fun `toAdd与roleChanges保持新名单顺序 toRemove保持在册顺序`() {
        val roster = listOf(
            testRosterMember(3, "丙"),
            testRosterMember(1, "甲"),
            testRosterMember(2, "乙"),
        )
        val parsed = testParsed(
            entries = listOf(
                testEntry("新1"),
                testEntry("乙", Role.ELDER),
                testEntry("新2"),
                testEntry("甲", Role.ELDER),
            ),
        )

        val plan = ready(RosterReplacePlanner.plan(parsed, roster.map { it.member }, roster))

        assertEquals(listOf("新1", "新2"), plan.toAdd.map { it.name })
        assertEquals(listOf("乙", "甲"), plan.roleChanges.map { it.member.canonicalName })
        assertEquals(listOf("丙"), plan.toRemove.map { it.member.canonicalName })
    }

    @Test
    fun `warnings原样保留到计划`() {
        val warnings = listOf("第 1 行：同名成员「甲」重复，已保留首次出现")
        val parsed = testParsed(entries = listOf(testEntry("甲")), warnings = warnings)

        val plan = ready(RosterReplacePlanner.plan(parsed, emptyList(), emptyList()))

        assertEquals(warnings, plan.warnings)
    }

    @Test
    fun `支持自定义上限`() {
        val parsed = testParsed(entries = listOf(testEntry("甲"), testEntry("乙")))

        assertEquals(
            RosterReplaceOutcome.TooMany(limit = 1, total = 2),
            RosterReplacePlanner.plan(parsed, emptyList(), emptyList(), limit = 1),
        )
    }

    @Test
    fun `负数上限抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            RosterReplacePlanner.plan(testParsed(entries = listOf(testEntry("甲"))), emptyList(), emptyList(), limit = -1)
        }
    }
}