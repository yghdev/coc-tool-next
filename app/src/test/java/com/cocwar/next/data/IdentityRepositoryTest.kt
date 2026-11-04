package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.MemberOperationEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.IdentityRepositoryImpl
import com.cocwar.next.domain.identity.IdentityOperationType
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 身份管理只读查询测试（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 重点：待确认清单的排序与字段、影响面计数、同场冲突场次名、合并建议输入的
 * 「每个成员 DISTINCT 事件集合」都要一次查询得到，不能逐场/逐成员 N+1。
 */
@RunWith(AndroidJUnit4::class)
class IdentityRepositoryTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: IdentityRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = IdentityRepositoryImpl(
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
            warMemberDao = db.warMemberDao(),
            memberOperationDao = db.memberOperationDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `待确认清单只含 pending 且按场次倒序与 rank 升序`() = runBlocking {
        val memberA = insertMember("余味")
        val memberB = insertMember("余味1")
        insertEvent(eventId = "evt-old", createdAt = TestData.MARCH_2026_START, name = "0260301")
        insertEvent(eventId = "evt-new", createdAt = TestData.MARCH_2026_MID, name = "0260302")
        // 旧场：rank 2 先写、rank 1 后写；有一个 confirmed 必须被排除。
        val memberC = insertMember("确认者")
        insertWarMember("evt-old", memberA, rank = 2, playerName = "余味", linkStatus = LinkStatus.PENDING)
        insertWarMember("evt-old", memberB, rank = 1, playerName = "余味1", linkStatus = LinkStatus.PENDING)
        insertWarMember("evt-old", memberC, rank = 3, playerName = "确认者", linkStatus = LinkStatus.CONFIRMED)
        // 新场：只有一条 pending。
        insertWarMember("evt-new", memberA, rank = 1, playerName = "余味", linkStatus = LinkStatus.PENDING)

        val pending = repository.observePendingIdentities().first()

        assertEquals(3, pending.size)
        assertEquals(
            listOf("evt-new", "evt-old", "evt-old"),
            pending.map { it.eventId },
        )
        assertEquals("新场在前；同场 rank 升序", listOf(1, 1, 2), pending.map { it.rank })
        val newest = pending.first()
        assertEquals("0260302", newest.eventName)
        assertEquals(TestData.MARCH_2026_MID, newest.eventCreatedAt)
        assertEquals("余味", newest.playerName)
        assertEquals(memberA, newest.memberId)
        assertEquals("余味", newest.memberName)
        assertTrue(newest.warMemberId > 0L)
    }

    @Test
    fun `待确认清单为空时返回空列表`() = runBlocking {
        assertTrue(repository.observePendingIdentities().first().isEmpty())
    }

    @Test
    fun `待确认清单 Flow 在确认后重新发射`() = runBlocking {
        val memberId = insertMember("余味")
        insertEvent(eventId = "evt-flow", createdAt = TestData.MARCH_2026_START, name = "0260301")
        val warMemberId = insertWarMember(
            "evt-flow",
            memberId,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )

        assertEquals(1, repository.observePendingIdentities().first().size)

        db.warMemberDao().updateMemberIdAndLinkStatus(
            warMemberId = warMemberId,
            memberId = memberId,
            linkStatus = LinkStatus.CONFIRMED.wireValue,
        )

        assertTrue(repository.observePendingIdentities().first().isEmpty())
    }

    @Test
    fun `操作历史按 createdAt 倒序与 id 倒序`() = runBlocking {
        insertOperation(IdentityOperationType.RENAME, "旧名", "新名", 2, createdAt = 1_700_000_000_000L)
        insertOperation(IdentityOperationType.MERGE, "A", "B", 3, createdAt = 1_700_000_100_000L)
        insertOperation(IdentityOperationType.BATCH_CORRECT, "批量纠正", "B", 1, createdAt = 1_700_000_100_000L)

        val operations = repository.observeOperations().first()

        assertEquals(
            listOf(
                IdentityOperationType.BATCH_CORRECT,
                IdentityOperationType.MERGE,
                IdentityOperationType.RENAME,
            ),
            operations.map { it.type },
        )
        assertEquals("同 createdAt 时按自增 id 倒序", true, operations[0].id > operations[1].id)
        assertEquals(1_700_000_100_000L, operations[0].createdAt)
        assertEquals(1_700_000_000_000L, operations[2].createdAt)
    }

    @Test
    fun `改名影响面包含在册与参战记录数`() = runBlocking {
        val memberId = insertMember("余味")
        insertRoster(memberId, Role.ELDER, TestData.MARCH_2026_START, 1024)
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        insertWarMember("evt-1", memberId, rank = 1, linkStatus = LinkStatus.PENDING)
        insertWarMember("evt-2", memberId, rank = 1, linkStatus = LinkStatus.CONFIRMED)

        val impact = requireNotNull(repository.getRenameImpact(memberId))

        assertEquals(memberId, impact.member.id)
        assertEquals("余味", impact.member.canonicalName)
        assertTrue(impact.inRoster)
        assertEquals(2, impact.warRecordCount)
        assertEquals(1, impact.pendingRecordCount)
    }

    @Test
    fun `改名影响面成员不存在返回 null`() = runBlocking {
        assertNull(repository.getRenameImpact(999_000L))
    }

    @Test
    fun `合并影响面含双方计数在册标记与同场场次名`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(source, Role.MEMBER, TestData.MARCH_2026_START, 1024)
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        insertEvent("evt-3", TestData.MARCH_2026_END - 1000L, "0260303")
        insertWarMember("evt-1", source, rank = 1, playerName = "余味")
        insertWarMember("evt-2", source, rank = 1, playerName = "余味")
        insertWarMember("evt-2", target, rank = 2, playerName = "余味1")
        insertWarMember("evt-3", target, rank = 1, playerName = "余味1")

        val impact = requireNotNull(repository.getMergeImpact(source, target))

        assertEquals(source, impact.source.id)
        assertEquals(target, impact.target.id)
        assertEquals(2, impact.sourceWarRecordCount)
        assertEquals(2, impact.targetWarRecordCount)
        assertTrue(impact.sourceInRoster)
        assertTrue(!impact.targetInRoster)
        assertEquals("同场场次名必须一次 JOIN 查全", listOf("0260302"), impact.coOccurringEventNames)
    }

    @Test
    fun `合并影响面无同场冲突时列表为空`() = runBlocking {
        val source = insertMember("甲")
        val target = insertMember("乙")
        insertEvent("evt-s", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-t", TestData.MARCH_2026_MID, "0260302")
        insertWarMember("evt-s", source, rank = 1, playerName = "甲")
        insertWarMember("evt-t", target, rank = 1, playerName = "乙")

        val impact = requireNotNull(repository.getMergeImpact(source, target))

        assertTrue(impact.coOccurringEventNames.isEmpty())
        assertEquals(1, impact.sourceWarRecordCount)
        assertEquals(1, impact.targetWarRecordCount)
    }

    @Test
    fun `合并影响面任一身份不存在返回 null`() = runBlocking {
        val memberId = insertMember("余味")

        assertNull(repository.getMergeImpact(memberId, 999_000L))
        assertNull(repository.getMergeImpact(999_000L, memberId))
    }

    @Test
    fun `合并建议输入每成员去重事件集合并含零参战成员`() = runBlocking {
        val memberA = insertMember("甲")
        val memberB = insertMember("乙")
        val memberC = insertMember("丙")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        // A 在两场；B 与 A 同场一次（DISTINCT 后仍是一条）。
        insertWarMember("evt-1", memberA, rank = 1, playerName = "甲")
        insertWarMember("evt-2", memberA, rank = 1, playerName = "甲")
        insertWarMember("evt-1", memberB, rank = 2, playerName = "乙")
        // C 没有任何参战记录。

        val histories = repository.getMemberEventHistories()

        assertEquals(listOf(memberA, memberB, memberC), histories.map { it.member.id })
        assertEquals(setOf("evt-1", "evt-2"), histories[0].eventIds)
        assertEquals(setOf("evt-1"), histories[1].eventIds)
        assertTrue(histories[2].eventIds.isEmpty())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertRoster(memberId: Long, role: Role, joinedAt: Long?, sortOrder: Int) {
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberId,
                role = role.wireValue,
                joinedAt = joinedAt,
                sortOrder = sortOrder,
            ),
        )
    }

    private suspend fun insertEvent(eventId: String, createdAt: Long, name: String) {
        db.insertEvent(TestData.warEvent(id = eventId, createdAt = createdAt, name = name))
    }

    private suspend fun insertWarMember(
        eventId: String,
        memberId: Long,
        rank: Int,
        playerName: String = "余味",
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    ): Long = db.warMemberDao().insert(
        TestEntities.warMember(
            eventId = eventId,
            memberId = memberId,
            rank = rank,
            rawName = playerName,
            playerName = playerName,
            linkStatus = linkStatus.wireValue,
        ),
    )

    private suspend fun insertOperation(
        type: IdentityOperationType,
        sourceName: String,
        targetName: String,
        affected: Int,
        createdAt: Long,
    ) {
        db.memberOperationDao().insert(
            MemberOperationEntity(
                type = type.wireValue,
                sourceMemberId = null,
                sourceName = sourceName,
                targetMemberId = null,
                targetName = targetName,
                affectedWarRecords = affected,
                createdAt = createdAt,
            ),
        )
    }
}
