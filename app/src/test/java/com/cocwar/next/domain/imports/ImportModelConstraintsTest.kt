package com.cocwar.next.domain.imports

import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitRow
import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportDraftAttack
import com.cocwar.next.domain.imports.ImportDraftRow
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.imports.ImportIssueSeverity
import com.cocwar.next.domain.imports.ImportParseIssue
import com.cocwar.next.domain.imports.ImportParseResult
import com.cocwar.next.domain.imports.MemberSuggestion
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入契约模型的构造约束（PRD FR-1.1 / 1.4 / 1.6 / 7.5 / 6.8）。
 *
 * 这些约束是「不产出半份数据」「库内永不出现 -1」「同场 playerName 唯一」的最后闸门。
 */
class ImportModelConstraintsTest {

    private companion object {
        const val CREATED_AT: Long = 1_764_000_000_000L
    }

    private fun attack(
        order: Int = 1,
        destruction: Int = 0,
        opponentRank: Int? = null,
        rawStars: Int? = null,
    ): ImportDraftAttack = ImportDraftAttack(
        order = order,
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    private fun draftRow(
        rank: Int = 1,
        rawName: String = "张三",
        totalStars: Int = 0,
        attacks: List<ImportDraftAttack> = listOf(attack()),
    ): ImportDraftRow = ImportDraftRow(
        rank = rank,
        rawName = rawName,
        totalStars = totalStars,
        attacks = attacks,
    )

    private fun draft(
        rows: List<ImportDraftRow> = listOf(draftRow()),
        warnings: List<String> = emptyList(),
    ): ImportDraft = ImportDraft(
        type = WarType.WAR,
        createdAt = CREATED_AT,
        rows = rows,
        warnings = warnings,
        unclearCellCount = 0,
    )

    private fun commitRow(
        rank: Int = 1,
        playerName: String = "张三",
        totalStars: Int = 0,
        attacks: List<ImportAttackInput> = listOf(ImportAttackInput(1, 0, null)),
    ): ImportCommitRow = ImportCommitRow(
        rank = rank,
        rawName = "张三",
        playerName = playerName,
        roleSnapshot = Role.MEMBER,
        totalStars = totalStars,
        linkStatus = LinkStatus.CONFIRMED,
        identity = ImportIdentityChoice.New("张三"),
        attacks = attacks,
    )

    // ------------------------------------------------------------------
    // ImportDraft / ImportDraftRow
    // ------------------------------------------------------------------

    @Test
    fun `草稿至少要有一行成员`() {
        assertThrows(IllegalArgumentException::class.java) { draft(rows = emptyList()) }
    }

    @Test
    fun `草稿rank必须唯一`() {
        assertThrows(IllegalArgumentException::class.java) {
            draft(rows = listOf(draftRow(rank = 1), draftRow(rank = 1, rawName = "李四")))
        }
    }

    @Test
    fun `草稿rank必须是1到N连续行序`() {
        assertThrows(IllegalArgumentException::class.java) {
            draft(rows = listOf(draftRow(rank = 1), draftRow(rank = 3, rawName = "李四")))
        }
    }

    @Test
    fun `草稿warnings最多200条`() {
        assertThrows(IllegalArgumentException::class.java) {
            draft(warnings = List(201) { "提示 $it" })
        }
        // 200 条是允许的上界。
        assertEquals(200, draft(warnings = List(200) { "提示 $it" }).warnings.size)
    }

    @Test
    fun `草稿行星数必须是-1或0到6`() {
        assertThrows(IllegalArgumentException::class.java) { draftRow(totalStars = 7) }
        assertEquals(-1, draftRow(totalStars = -1).totalStars)
        assertEquals(6, draftRow(totalStars = 6).totalStars)
    }

    @Test
    fun `草稿行名字不能为空 进攻order不能重复`() {
        assertThrows(IllegalArgumentException::class.java) { draftRow(rawName = " ") }
        assertThrows(IllegalArgumentException::class.java) {
            draftRow(attacks = listOf(attack(order = 1), attack(order = 1)))
        }
    }

    @Test
    fun `草稿进攻摧毁率-1合法 越界非法`() {
        assertEquals(-1, attack(destruction = -1).destruction)
        assertThrows(IllegalArgumentException::class.java) { attack(destruction = 101) }
        assertThrows(IllegalArgumentException::class.java) { attack(destruction = -2) }
    }

    @Test
    fun `草稿进攻对手序号必须1到50或null`() {
        assertEquals(null, attack(opponentRank = null).opponentRank)
        assertEquals(50, attack(opponentRank = 50).opponentRank)
        assertThrows(IllegalArgumentException::class.java) { attack(opponentRank = 0) }
        assertThrows(IllegalArgumentException::class.java) { attack(opponentRank = 51) }
    }

    @Test
    fun `草稿进攻原始星数必须0到3或null`() {
        assertThrows(IllegalArgumentException::class.java) { attack(rawStars = 4) }
        assertEquals(3, attack(rawStars = 3).rawStars)
    }

    // ------------------------------------------------------------------
    // ImportParseResult
    // ------------------------------------------------------------------

    @Test
    fun `解析失败必须给出ERROR`() {
        assertThrows(IllegalArgumentException::class.java) {
            ImportParseResult(draft = null, issues = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImportParseResult(
                draft = null,
                issues = listOf(ImportParseIssue(ImportIssueSeverity.WARNING, "只是提示")),
            )
        }
    }

    @Test
    fun `解析成功不能再带ERROR`() {
        assertThrows(IllegalArgumentException::class.java) {
            ImportParseResult(
                draft = draft(),
                issues = listOf(ImportParseIssue(ImportIssueSeverity.ERROR, "错误")),
            )
        }
    }

    @Test
    fun `解析结果的hasErrors与warnings口径`() {
        val warning = ImportParseIssue(ImportIssueSeverity.WARNING, "提示")
        val success = ImportParseResult(draft = draft(), issues = listOf(warning))

        assertFalse(success.hasErrors)
        assertEquals(listOf(warning), success.warnings)

        val failure = ImportParseResult(
            draft = null,
            issues = listOf(ImportParseIssue(ImportIssueSeverity.ERROR, "错误")),
        )
        assertTrue(failure.hasErrors)
        assertTrue(failure.warnings.isEmpty())
    }

    // ------------------------------------------------------------------
    // ImportCommitRequest / ImportCommitRow
    // ------------------------------------------------------------------

    @Test
    fun `提交请求时间必须为正 行不能为空`() {
        assertThrows(IllegalArgumentException::class.java) {
            ImportCommitRequest(type = WarType.WAR, createdAt = 0L, rows = listOf(commitRow()))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImportCommitRequest(type = WarType.WAR, createdAt = CREATED_AT, rows = emptyList())
        }
    }

    @Test
    fun `提交请求rank与playerName必须唯一`() {
        assertThrows(IllegalArgumentException::class.java) {
            ImportCommitRequest(
                type = WarType.WAR,
                createdAt = CREATED_AT,
                rows = listOf(commitRow(rank = 1), commitRow(rank = 1, playerName = "李四")),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImportCommitRequest(
                type = WarType.WAR,
                createdAt = CREATED_AT,
                rows = listOf(commitRow(rank = 1), commitRow(rank = 2, playerName = "张三")),
            )
        }
    }

    @Test
    fun `自定义战报名不能是空白串`() {
        assertThrows(IllegalArgumentException::class.java) {
            ImportCommitRequest(
                type = WarType.WAR,
                createdAt = CREATED_AT,
                name = "   ",
                rows = listOf(commitRow()),
            )
        }
    }

    @Test
    fun `提交行totalStars不能为负 进攻order不能重复`() {
        assertThrows(IllegalArgumentException::class.java) { commitRow(totalStars = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            commitRow(
                attacks = listOf(
                    ImportAttackInput(1, 0, null),
                    ImportAttackInput(1, 100, 2),
                ),
            )
        }
    }

    @Test
    fun `提交进攻值域与草稿一致`() {
        assertThrows(IllegalArgumentException::class.java) { ImportAttackInput(1, 101, null) }
        assertThrows(IllegalArgumentException::class.java) { ImportAttackInput(1, 0, 51) }
        assertThrows(IllegalArgumentException::class.java) { ImportAttackInput(1, 0, null, rawStars = 4) }
        assertEquals(0, ImportAttackInput(1, 0, null).destruction)
    }

    @Test
    fun `身份选择 memberId必须为正 新成员名字不能为空`() {
        assertThrows(IllegalArgumentException::class.java) { ImportIdentityChoice.Existing(0L) }
        assertThrows(IllegalArgumentException::class.java) { ImportIdentityChoice.New(" ") }
        assertEquals(5L, (ImportIdentityChoice.Existing(5L) as ImportIdentityChoice.Existing).memberId)
    }

    // ------------------------------------------------------------------
    // 匹配与提示词契约
    // ------------------------------------------------------------------

    @Test
    fun `候选建议相似度必须在0到1`() {
        assertThrows(IllegalArgumentException::class.java) {
            MemberSuggestion(memberId = 1L, canonicalName = "余味", similarity = 1.1, inRoster = true)
        }
        assertEquals(1.0, MemberSuggestion(1L, "余味", 1.0, true).similarity, 1e-9)
    }

    @Test
    fun `匹配结果 best必须在suggestions里 rowIndex不能为负`() {
        val best = MemberSuggestion(1L, "余味", 1.0, true)
        assertThrows(IllegalArgumentException::class.java) {
            ImportRowIdentityMatch(
                rowIndex = 0,
                rawName = "余味",
                gate = com.cocwar.next.domain.imports.IdentityMatchGate.EXACT_UNIQUE,
                suggestions = emptyList(),
                bestSuggestion = best,
                recommendedLinkStatus = LinkStatus.CONFIRMED,
                alternativeCandidateCount = 0,
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            ImportRowIdentityMatch(
                rowIndex = -1,
                rawName = "余味",
                gate = com.cocwar.next.domain.imports.IdentityMatchGate.NO_MATCH,
                suggestions = emptyList(),
                bestSuggestion = null,
                recommendedLinkStatus = LinkStatus.CONFIRMED,
                alternativeCandidateCount = 0,
            )
        }
    }

    @Test
    fun `提示词上下文名单最多60个`() {
        assertThrows(IllegalArgumentException::class.java) {
            com.cocwar.next.domain.imports.ImportPromptContext(
                type = WarType.WAR,
                rosterNames = List(61) { "成员$it" },
            )
        }
        assertEquals(
            60,
            com.cocwar.next.domain.imports.ImportPromptContext(
                type = WarType.WAR,
                rosterNames = List(60) { "成员$it" },
            ).memberCount,
        )
    }
}
