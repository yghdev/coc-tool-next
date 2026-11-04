package com.cocwar.next.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 身份管理模型 init 约束（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 校验器与 planner 的输出会被 UI 直接渲染，非法值必须在构造时失败。
 */
class IdentityModelsConstraintsTest {

    private val member = identityMember(1, "余味")

    @Test
    fun `MergeSuggestion 必须是两个不同身份且相似度在0到1`() {
        val second = identityMember(2, "余味1")
        assertEquals(1.0, MergeSuggestion(member, second, 1.0).similarity, 1e-12)
        assertEquals(0.0, MergeSuggestion(member, second, 0.0).similarity, 1e-12)

        assertThrows(IllegalArgumentException::class.java) {
            MergeSuggestion(member, member, 1.0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MergeSuggestion(member, second, -0.01)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MergeSuggestion(member, second, 1.01)
        }
    }

    @Test
    fun `MemberOperationImpact 计数字段不能为负`() {
        assertEquals(3, renameImpact(member, warRecordCount = 3).warRecordCount)

        assertThrows(IllegalArgumentException::class.java) {
            renameImpact(member, warRecordCount = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            renameImpact(member, pendingRecordCount = -1)
        }
    }

    @Test
    fun `MergeImpact source与target必须是不同身份`() {
        val target = identityMember(2, "余味1")

        assertEquals(emptyList<String>(), mergeImpact(member, target).coOccurringEventNames)
        assertThrows(IllegalArgumentException::class.java) {
            mergeImpact(member, member)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MergeImpact(member, target, -1, 0, false, false)
        }
    }

    @Test
    fun `IdentityOperation 快照字段约束`() {
        val operation = IdentityOperation(
            id = 1L,
            type = IdentityOperationType.MERGE,
            sourceMemberId = 1L,
            sourceName = "余味",
            targetMemberId = 2L,
            targetName = "余味1",
            affectedWarRecords = 3,
            createdAt = IDENTITY_TEST_TIME,
        )
        assertEquals(3, operation.affectedWarRecords)

        assertThrows(IllegalArgumentException::class.java) { operation.copy(sourceMemberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { operation.copy(targetMemberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { operation.copy(sourceName = " ") }
        assertThrows(IllegalArgumentException::class.java) { operation.copy(targetName = " ") }
        assertThrows(IllegalArgumentException::class.java) { operation.copy(affectedWarRecords = -1) }
        assertThrows(IllegalArgumentException::class.java) { operation.copy(createdAt = 0L) }
    }

    @Test
    fun `PendingIdentityRecord 字段约束`() {
        val record = PendingIdentityRecord(
            warMemberId = 1L,
            eventId = "event-1",
            eventName = "0260901",
            eventCreatedAt = IDENTITY_TEST_TIME,
            rank = 3,
            playerName = "余味",
            memberId = 1L,
            memberName = "余味",
        )
        assertEquals(3, record.rank)

        assertThrows(IllegalArgumentException::class.java) { record.copy(warMemberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { record.copy(eventId = " ") }
        assertThrows(IllegalArgumentException::class.java) { record.copy(rank = 0) }
        assertThrows(IllegalArgumentException::class.java) { record.copy(playerName = " ") }
    }

    @Test
    fun `IdentityOperationType 契约值映射`() {
        assertEquals(IdentityOperationType.RENAME, IdentityOperationType.fromWire("rename"))
        assertEquals(IdentityOperationType.MERGE, IdentityOperationType.fromWire("merge"))
        assertEquals(IdentityOperationType.BATCH_CORRECT, IdentityOperationType.fromWire("batchCorrect"))
        assertNull(IdentityOperationType.fromWire("unknown"))
    }

    @Test
    fun `校验器输出满足模型约束`() {
        val target = identityMember(2, "余味1")
        val impact = mergeImpact(member, target, sourceInRoster = true)
        val validation = MergeMemberValidator.validate(member, target, impact, keepRosterOf = null)

        val ready = validation as MergeValidation.Ready
        assertEquals(1L, ready.impact.source.id)
        assertEquals(2L, ready.impact.target.id)
        assertEquals(KeepRoster.SOURCE, ready.keepRosterOf)
    }

    @Test
    fun `建议输出满足模型约束`() {
        val histories = listOf(
            history(member, setOf("e1")),
            history(identityMember(2, "余味"), setOf("e2")),
        )

        val suggestion = MergeSuggestionPlanner.suggest(histories).single()

        assertEquals(1L, suggestion.first.id)
        assertEquals(2L, suggestion.second.id)
        assertEquals(true, suggestion.similarity in 0.0..1.0)
    }
}
