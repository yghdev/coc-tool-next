package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.ImportCommitException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 删除 → 撤销还原测试（PRD FR-2.3 / 4.8 / RL-3）。
 *
 * 「撤销」是完整还原的承诺：**业务字段**（7.8 字段清单）必须逐项一致；
 * 内部自增主键与 `importedAt` 允许变化（FR-2.3 明确不还原内部 id）。
 */
@RunWith(AndroidJUnit4::class)
class WarEventRestoreTest {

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
    fun `RL-3 删除后撤销业务字段逐项一致`() = runBlocking {
        val snapshot = seedDetailedEvent()

        repository.deleteEvent(snapshot.event.id)
        assertNull(repository.getEventDetail(snapshot.event.id))
        assertEquals(0, db.rowCount("war_events"))
        assertEquals(0, db.rowCount("war_members"))
        assertEquals(0, db.rowCount("attacks"))

        repository.restoreEvent(snapshot)

        val restored = requireNotNull(repository.getEventDetail(snapshot.event.id))
        assertEquals(snapshot.event.id, restored.event.id)
        assertEquals(snapshot.event.externalKey, restored.event.externalKey)
        assertEquals(snapshot.event.name, restored.event.name)
        assertEquals(snapshot.event.type, restored.event.type)
        assertEquals(snapshot.event.round, restored.event.round)
        assertEquals(snapshot.event.clanTotalStars, restored.event.clanTotalStars)
        assertEquals(snapshot.event.clanTotalDestruction, restored.event.clanTotalDestruction)
        assertEquals(snapshot.event.isSample, restored.event.isSample)
        assertEquals(snapshot.event.createdAt, restored.event.createdAt)
        assertTrue("importedAt 记为本次恢复时刻", restored.event.importedAt >= snapshot.event.importedAt)

        assertEquals("成员数量一致", snapshot.members.size, restored.members.size)
        snapshot.members.forEachIndexed { index, expected ->
            val actual = restored.members[index]
            assertMemberBusinessEquals(expected.warMember, actual.warMember, restored.event.id)
            assertEquals(
                "进攻业务字段一致：${expected.warMember.playerName}",
                expected.attacks.map(::attackFields),
                actual.attacks.map(::attackFields),
            )
            assertTrue("进攻必须挂到恢复后的参战记录", actual.attacks.all { it.warMemberId == actual.warMember.id })
        }

        assertEquals(
            "撤销后统计与列表可查",
            listOf(snapshot.event.id),
            repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 3).first().map { it.id },
        )
    }

    @Test
    fun `externalKey 冲突时拒绝恢复且不产生数据`() = runBlocking {
        val snapshot = seedDetailedEvent()
        repository.deleteEvent(snapshot.event.id)
        // 另一场已经占用了同一个 externalKey（备份里同一场已在库）：不允许重复恢复。
        db.insertEvent(TestData.warEvent(id = "other-event").copy(externalKey = snapshot.event.externalKey))

        val failure = runCatching { repository.restoreEvent(snapshot) }.exceptionOrNull()

        assertTrue("期望 externalKey 冲突，实际：${failure ?: "恢复成功"}", failure is ImportCommitException)
        assertEquals(1, db.rowCount("war_events"))
        assertNull(db.warEventDao().getById(snapshot.event.id))
        assertEquals(0, db.rowCount("war_members"))
        assertEquals(0, db.rowCount("attacks"))
    }

    @Test
    fun `战报 id 已存在时拒绝恢复`() = runBlocking {
        val snapshot = seedDetailedEvent()

        val failure = runCatching { repository.restoreEvent(snapshot) }.exceptionOrNull()

        assertTrue("不能重复恢复同一场", failure is ImportCommitException)
        assertEquals(1, db.rowCount("war_events"))
        assertEquals(2, db.rowCount("war_members"))
        assertEquals("成员 1 有 2 次进攻 + 成员 2 有 1 次", 3, db.rowCount("attacks"))
    }

    /**
     * 固定 fixture：一场带 `isSample` 标记的部落战，覆盖非空/空对手序号与非空/空原始星数。
     */
    private suspend fun seedDetailedEvent(): WarEventDetail {
        val memberLeader = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberElder = db.insertMember(TestData.member(canonicalName = "余味1"))
        val event = TestData.warEvent(
            id = "evt-restore",
            createdAt = TestData.MARCH_2026_MID,
            name = "0260302",
            isSample = true,
        )
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberLeader,
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        role = Role.LEADER,
                        totalStars = 3,
                    ),
                    TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 3),
                    TestData.attack(order = 2, destruction = 0),
                ),
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberElder,
                        rank = 2,
                        rawName = "余味1",
                        playerName = "余味2",
                        role = Role.ELDER,
                        totalStars = 2,
                        linkStatus = LinkStatus.PENDING,
                    ),
                    TestData.attack(order = 1, destruction = 75, opponentRank = 9, rawStars = 2),
                ),
            ),
        )
        return requireNotNull(repository.getEventDetail(event.id))
    }

    private fun assertMemberBusinessEquals(expected: WarMember, actual: WarMember, eventId: String) {
        assertEquals(eventId, actual.eventId)
        assertEquals(expected.memberId, actual.memberId)
        assertEquals(expected.rawName, actual.rawName)
        assertEquals(expected.playerName, actual.playerName)
        assertEquals(expected.rank, actual.rank)
        assertEquals(expected.roleSnapshot, actual.roleSnapshot)
        assertEquals(expected.totalStars, actual.totalStars)
        assertEquals(expected.linkStatus, actual.linkStatus)
    }

    /** 进攻业务字段（不含内部 id 与所属参战记录 id）。 */
    private fun attackFields(attack: Attack): List<Any?> =
        listOf(attack.order, attack.destruction, attack.opponentRank, attack.rawStars)
}