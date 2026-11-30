package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.repository.MemberAlreadyInEventException
import com.cocwar.next.domain.repository.WarMemberNameConflictException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 参战记录编辑测试（PRD FR-3.3 本场改名 / FR-1.10 身份纠正 / RL-2）。
 *
 * 两条硬规则：
 * - 本场改名撞到已存在的名字 ⇒ **直接拒绝**，不自动加编号、不合并（RL-2）；
 * - 身份纠正只改 `memberId` + `linkStatus`，`rawName` / `playerName` / `rank` / 进攻一律不动。
 */
@RunWith(AndroidJUnit4::class)
class WarMemberEditTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: WarEventRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = WarEventRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),

            traceDao = db.recognitionTraceDao(),


            store = FakeTraceStore(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `本场改名同时改 playerName 与 rawName`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val attacksBefore = db.attackDao().getByWarMember(targetId)

        repository.renameWarMember(targetId, "改过的名字")

        val renamed = db.warMemberDao().getById(targetId)!!
        assertEquals("改过的名字", renamed.playerName)
        assertEquals("本场改名 = 这条记录的名字就是它", "改过的名字", renamed.rawName)
        assertEquals(LinkStatus.PENDING.wireValue, renamed.linkStatus)
        assertEquals("其他成员不受影响", "余味", db.warMemberDao().getById(warMemberId(seed.eventId, 1))!!.playerName)
        assertEquals(attacksBefore, db.attackDao().getByWarMember(targetId))
    }

    @Test
    fun `RL-2 本场改名撞到已存在名字被拒绝且数据不变`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val membersBefore = db.warMemberDao().getByEvent(seed.eventId)
        val attacksBefore = db.attackDao().getByEvent(seed.eventId)

        val failure = runCatching { repository.renameWarMember(targetId, "余味") }.exceptionOrNull()

        assertTrue("期望改名冲突，实际：${failure ?: "改名成功"}", failure is WarMemberNameConflictException)
        assertEquals("余味", (failure as WarMemberNameConflictException).conflictName)
        assertEquals("改名冲突不得改动任何参战记录", membersBefore, db.warMemberDao().getByEvent(seed.eventId))
        assertEquals("改名冲突不得改动进攻", attacksBefore, db.attackDao().getByEvent(seed.eventId))
    }

    @Test
    fun `本场改名空白被拒绝`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val before = db.warMemberDao().getById(targetId)

        val failure = runCatching { repository.renameWarMember(targetId, "  ") }.exceptionOrNull()

        assertTrue("期望拒绝空白名", failure is IllegalArgumentException)
        assertEquals(before, db.warMemberDao().getById(targetId))
    }

    @Test
    fun `身份纠正只改 memberId 与 linkStatus`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val before = db.warMemberDao().getById(targetId)!!
        val attacksBefore = db.attackDao().getByWarMember(targetId)
        val eventBefore = db.warEventDao().getById(seed.eventId)!!

        repository.updateWarMemberIdentity(targetId, seed.memberC)

        val corrected = db.warMemberDao().getById(targetId)!!
        assertEquals("只改身份关联", seed.memberC, corrected.memberId)
        assertEquals("纠正后视为已确认", LinkStatus.CONFIRMED.wireValue, corrected.linkStatus)
        assertEquals("rawName 一律不动", before.rawName, corrected.rawName)
        assertEquals("playerName 一律不动", before.playerName, corrected.playerName)
        assertEquals(before.rank, corrected.rank)
        assertEquals(before.roleSnapshot, corrected.roleSnapshot)
        assertEquals(before.totalStars, corrected.totalStars)
        assertEquals("进攻数据一律不动", attacksBefore, db.attackDao().getByWarMember(targetId))
        assertEquals("汇总不变", eventBefore.clanTotalStars, db.warEventDao().getById(seed.eventId)!!.clanTotalStars)
        assertEquals(eventBefore.clanTotalDestruction, db.warEventDao().getById(seed.eventId)!!.clanTotalDestruction)
    }

    @Test
    fun `身份纠正到本场已有成员被拒绝`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val membersBefore = db.warMemberDao().getByEvent(seed.eventId)

        val failure = runCatching {
            repository.updateWarMemberIdentity(targetId, seed.memberA)
        }.exceptionOrNull()

        assertTrue(
            "一个真实成员不可能一场出现两次，实际：${failure ?: "纠正成功"}",
            failure is MemberAlreadyInEventException,
        )
        assertEquals(seed.memberA, (failure as MemberAlreadyInEventException).memberId)
        assertEquals(membersBefore, db.warMemberDao().getByEvent(seed.eventId))
    }

    @Test
    fun `身份纠正到不存在的目标被拒绝`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val before = db.warMemberDao().getById(targetId)

        val failure = runCatching {
            repository.updateWarMemberIdentity(targetId, 999_000L)
        }.exceptionOrNull()

        assertTrue("期望拒绝未知身份", failure is IllegalArgumentException)
        assertEquals(before, db.warMemberDao().getById(targetId))
    }

    @Test
    fun `身份纠正可撤销`() = runBlocking {
        val seed = seedEvent()
        val targetId = warMemberId(seed.eventId, rank = 2)
        val before = db.warMemberDao().getById(targetId)!!

        repository.updateWarMemberIdentity(targetId, seed.memberC)
        assertEquals(seed.memberC, db.warMemberDao().getById(targetId)!!.memberId)

        // 撤销 = 改回原 memberId 与原 linkStatus（PRD FR-1.10「支持撤销」）。
        repository.updateWarMemberIdentity(targetId, seed.memberB, LinkStatus.PENDING)

        val reverted = db.warMemberDao().getById(targetId)!!
        assertEquals(before.memberId, reverted.memberId)
        assertEquals(before.linkStatus, reverted.linkStatus)
        assertEquals(before.rawName, reverted.rawName)
        assertEquals(before.playerName, reverted.playerName)
        assertEquals(before.rank, reverted.rank)
        assertEquals(before.totalStars, reverted.totalStars)
    }

    /**
     * 固定 fixture：一场两人部落战 + 场外第三个身份。
     * rank 2 的参战记录初始 `linkStatus = pending`（模拟同名多候选预选）。
     */
    private suspend fun seedEvent(): Seed {
        val memberA = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberB = db.insertMember(TestData.member(canonicalName = "余味1"))
        val memberC = db.insertMember(TestData.member(canonicalName = "余味2"))
        val event = TestData.warEvent(id = "evt-1")
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberA,
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        totalStars = 3,
                    ),
                    TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 3),
                ),
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberB,
                        rank = 2,
                        rawName = "余味1",
                        playerName = "余味1",
                        totalStars = 2,
                        linkStatus = LinkStatus.PENDING,
                    ),
                    TestData.attack(order = 1, destruction = 75, opponentRank = 2, rawStars = 2),
                ),
            ),
        )
        return Seed(eventId = event.id, memberA = memberA, memberB = memberB, memberC = memberC)
    }

    private suspend fun warMemberId(eventId: String, rank: Int): Long =
        db.warMemberDao().getByEvent(eventId).single { it.rank == rank }.id

    private data class Seed(
        val eventId: String,
        val memberA: Long,
        val memberB: Long,
        val memberC: Long,
    )
}