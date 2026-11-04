package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.IdentityCommandRepositoryImpl
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.repository.MemberIdentityNotFoundException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 批量纠正待确认身份测试（PRD FR-6.10 / 4.6.3）。
 *
 * 规则：只处理 pending 记录；目标身份已经在该场的记录**跳过并计数**；
 * 任一条失效输入都让整个事务回滚（不允许改一半）。
 */
@RunWith(AndroidJUnit4::class)
class PendingCorrectionTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: IdentityCommandRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = IdentityCommandRepositoryImpl(
            database = db,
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
    fun `批量纠正 pending 到目标并计数与写操作记录`() = runBlocking {
        val oldMember = insertMember("余味旧身份")
        val target = insertMember("余味目标")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        val first = insertWarMember("evt-1", oldMember, rank = 1, playerName = "余味", linkStatus = LinkStatus.PENDING)
        val second = insertWarMember("evt-2", oldMember, rank = 1, playerName = "余味", linkStatus = LinkStatus.PENDING)

        val result = repository.correctPendingIdentities(listOf(first, second), target, NOW)

        assertEquals(2, result.correctedCount)
        assertEquals(0, result.skippedCount)
        listOf(first, second).forEach { warMemberId ->
            val warMember = requireNotNull(db.warMemberDao().getById(warMemberId))
            assertEquals(target, warMember.memberId)
            assertEquals("confirmed", warMember.linkStatus)
            assertEquals("历史展示名不改", "余味", warMember.playerName)
        }
        val operation = db.memberOperationDao().getAllOrdered().single()
        assertEquals("batchCorrect", operation.type)
        assertEquals("批量纠正", operation.sourceName)
        assertEquals(target, operation.targetMemberId)
        assertEquals("余味目标", operation.targetName)
        assertEquals(2, operation.affectedWarRecords)
        assertEquals(NOW, operation.createdAt)
    }

    @Test
    fun `目标已在该场时跳过并计数且不写记录`() = runBlocking {
        val oldMember = insertMember("余味旧身份")
        val target = insertMember("余味目标")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertWarMember("evt-1", target, rank = 1, playerName = "余味目标", linkStatus = LinkStatus.CONFIRMED)
        val pendingId = insertWarMember(
            "evt-1",
            oldMember,
            rank = 2,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )

        val result = repository.correctPendingIdentities(listOf(pendingId), target, NOW)

        assertEquals(0, result.correctedCount)
        assertEquals(1, result.skippedCount)
        val pending = requireNotNull(db.warMemberDao().getById(pendingId))
        assertEquals("跳过的记录不得改动", oldMember, pending.memberId)
        assertEquals("pending", pending.linkStatus)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `非 pending 记录被拒绝且整体回滚`() = runBlocking {
        val oldMember = insertMember("余味旧身份")
        val target = insertMember("余味目标")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        val pendingId = insertWarMember(
            "evt-1",
            oldMember,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )
        val confirmedId = insertWarMember(
            "evt-2",
            oldMember,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.CONFIRMED,
        )

        val failure = runCatching {
            repository.correctPendingIdentities(listOf(pendingId, confirmedId), target, NOW)
        }.exceptionOrNull()

        assertTrue(
            "非 pending 记录必须拒绝，实际：${failure ?: "纠正成功"}",
            failure is IllegalStateException,
        )
        val pending = requireNotNull(db.warMemberDao().getById(pendingId))
        assertEquals("先处理的一条必须随事务回滚", oldMember, pending.memberId)
        assertEquals("pending", pending.linkStatus)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `重复 id 第二次校验失败并整体回滚`() = runBlocking {
        val oldMember = insertMember("余味旧身份")
        val target = insertMember("余味目标")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        val pendingId = insertWarMember(
            "evt-1",
            oldMember,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )

        val failure = runCatching {
            repository.correctPendingIdentities(listOf(pendingId, pendingId), target, NOW)
        }.exceptionOrNull()

        assertTrue("重复 id 属于失效输入", failure is IllegalStateException)
        val pending = requireNotNull(db.warMemberDao().getById(pendingId))
        assertEquals("第一次写入也必须回滚", oldMember, pending.memberId)
        assertEquals("pending", pending.linkStatus)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `空 ids 返回零且不写操作记录`() = runBlocking {
        val target = insertMember("余味目标")

        val result = repository.correctPendingIdentities(emptyList(), target, NOW)

        assertEquals(0, result.correctedCount)
        assertEquals(0, result.skippedCount)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `目标身份不存在抛异常且不改数据`() = runBlocking {
        val oldMember = insertMember("余味旧身份")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        val pendingId = insertWarMember(
            "evt-1",
            oldMember,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )

        val failure = runCatching {
            repository.correctPendingIdentities(listOf(pendingId), 999_000L, NOW)
        }.exceptionOrNull()

        assertTrue(failure is MemberIdentityNotFoundException)
        assertEquals(oldMember, db.warMemberDao().getById(pendingId)!!.memberId)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `参战记录不存在抛异常且不改数据`() = runBlocking {
        val target = insertMember("余味目标")

        val failure = runCatching {
            repository.correctPendingIdentities(listOf(999_000L), target, NOW)
        }.exceptionOrNull()

        assertTrue("期望 NoSuchElementException", failure is NoSuchElementException)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertEvent(eventId: String, createdAt: Long, name: String) {
        db.insertEvent(TestData.warEvent(id = eventId, createdAt = createdAt, name = name))
    }

    private suspend fun insertWarMember(
        eventId: String,
        memberId: Long,
        rank: Int,
        playerName: String,
        linkStatus: LinkStatus,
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

    private companion object {
        const val NOW: Long = 1_800_000_000_000L
    }
}
