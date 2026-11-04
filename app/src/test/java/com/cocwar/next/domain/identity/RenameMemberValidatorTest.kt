package com.cocwar.next.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 全局改名校验（PRD FR-6.6）：缺失 / trim 后空 / 未变化 / 占用 / 大小写敏感。
 */
class RenameMemberValidatorTest {

    private val member = identityMember(7, "张三")
    private val impact = renameImpact(member, inRoster = true, warRecordCount = 3, pendingRecordCount = 1)

    @Test
    fun `身份不存在返回MemberNotFound`() {
        assertEquals(
            RenameValidation.MemberNotFound,
            RenameMemberValidator.validate(impact = null, newName = "李四", occupiedNames = emptySet()),
        )
    }

    @Test
    fun `名字为空白返回EmptyName`() {
        listOf("", "   ", "\t\n").forEach { blank ->
            assertEquals(
                "「$blank」应视为空名字",
                RenameValidation.EmptyName,
                RenameMemberValidator.validate(impact, blank, emptySet()),
            )
        }
    }

    @Test
    fun `与当前名字相同返回UnchangedName`() {
        assertEquals(
            RenameValidation.UnchangedName,
            RenameMemberValidator.validate(impact, "张三", setOf("张三", "李四")),
        )
    }

    @Test
    fun `trim后与当前名字相同也返回UnchangedName`() {
        assertEquals(
            RenameValidation.UnchangedName,
            RenameMemberValidator.validate(impact, "  张三  ", emptySet()),
        )
    }

    @Test
    fun `被其他身份占用返回NameOccupied并带trim后的名字`() {
        val outcome = RenameMemberValidator.validate(impact, "  李四  ", setOf("李四", "王五"))

        assertEquals(RenameValidation.NameOccupied("李四"), outcome)
    }

    @Test
    fun `占用判断大小写敏感 与数据库唯一索引口径一致`() {
        val outcome = RenameMemberValidator.validate(impact, "ABC", setOf("abc"))

        assertEquals(RenameValidation.Ready(impact, "ABC"), outcome)
    }

    @Test
    fun `占用集合包含本人当前名字不影响改名`() {
        val outcome = RenameMemberValidator.validate(impact, "李四", setOf("张三"))

        assertEquals(RenameValidation.Ready(impact, "李四"), outcome)
    }

    @Test
    fun `合法改名返回trim后的名字与完整影响面`() {
        val outcome = RenameMemberValidator.validate(impact, "  李四  ", emptySet())

        assertEquals(RenameValidation.Ready(impact, "李四"), outcome)
        assertEquals(3, (outcome as RenameValidation.Ready).impact.warRecordCount)
        assertEquals(1, outcome.impact.pendingRecordCount)
        assertEquals("张三", outcome.impact.member.canonicalName)
    }

    @Test
    fun `占用集合为空时都可改名`() {
        assertEquals(
            RenameValidation.Ready(impact, "李四"),
            RenameMemberValidator.validate(impact, "李四", emptySet()),
        )
    }

    @Test
    fun `名字中间的空白保留 只trim首尾`() {
        val outcome = RenameMemberValidator.validate(impact, " 张 三 ", emptySet())

        assertEquals(RenameValidation.Ready(impact, "张 三"), outcome)
    }
}
