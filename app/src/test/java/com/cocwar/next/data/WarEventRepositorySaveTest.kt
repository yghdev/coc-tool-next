package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.DuplicateWarEventException
import com.cocwar.next.domain.repository.WarEventValidationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 事务保存测试（PRD FR-1.6 / 6.9 / 8.2）。
 *
 * 这是全产品最容易坏的位置之一：多表写入的事务边界。
 * 断言「失败时事件 / 参战 / 进攻一条都不落库」，而不是只断言异常类型。
 */
@RunWith(AndroidJUnit4::class)
class WarEventRepositorySaveTest {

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
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `保存战报成员与进攻逐字段落库并重算汇总`() = runBlocking {
        val memberLeader = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberElder = db.insertMember(TestData.member(canonicalName = "余味1"))
        val event = TestData.warEvent(
            id = "evt-1",
            createdAt = TestData.MARCH_2026_START,
            name = "0260301",
        )
        val warMembers = listOf(
            TestData.withAttacks(
                TestData.warMember(
                    eventId = event.id,
                    memberId = memberLeader,
                    rank = 1,
                    rawName = "余味",
                    playerName = "余味",
                    role = Role.LEADER,
                    totalStars = 3,
                ),
                TestData.attack(order = 2, destruction = 0, rawStars = 0),
                TestData.attack(order = 1, destruction = 100, opponentRank = 3, rawStars = 3),
            ),
            TestData.withAttacks(
                TestData.warMember(
                    eventId = event.id,
                    memberId = memberElder,
                    rank = 2,
                    rawName = "余味1",
                    playerName = "余味1",
                    role = Role.CO_LEADER,
                    totalStars = 2,
                    linkStatus = LinkStatus.PENDING,
                ),
                TestData.attack(order = 1, destruction = 75, opponentRank = 1, rawStars = 2),
            ),
        )

        repository.saveWarEvent(event, warMembers)

        val savedEvent = db.warEventDao().getById(event.id)!!
        assertEquals("0260301", savedEvent.name)
        assertEquals("war", savedEvent.type)
        assertEquals(0, savedEvent.round)
        assertEquals(5, savedEvent.clanTotalStars)
        // 已使用进攻（destruction > 0）为 100 与 75；空刀 0 不参与均值（PRD 6.9）。
        assertEquals("87.5%", savedEvent.clanTotalDestruction)
        assertEquals(TestData.MARCH_2026_START, savedEvent.createdAt)
        assertFalse(savedEvent.isSample)

        val savedMembers = db.warMemberDao().getByEvent(event.id)
        assertEquals(listOf(1, 2), savedMembers.map { it.rank })
        assertEquals(listOf(memberLeader, memberElder), savedMembers.map { it.memberId })
        assertEquals(listOf("余味", "余味1"), savedMembers.map { it.rawName })
        assertEquals(listOf("余味", "余味1"), savedMembers.map { it.playerName })
        assertEquals(listOf("leader", "coLeader"), savedMembers.map { it.roleSnapshot })
        assertEquals(listOf(3, 2), savedMembers.map { it.totalStars })
        assertEquals(listOf("confirmed", "pending"), savedMembers.map { it.linkStatus })
        assertTrue("参战记录主键必须由数据库自增分配", savedMembers.all { it.id > 0L })

        val leaderAttacks = db.attackDao().getByWarMember(savedMembers[0].id)
        assertEquals(listOf(1, 2), leaderAttacks.map { it.attackOrder })
        assertEquals(listOf(100, 0), leaderAttacks.map { it.destruction })
        assertEquals(listOf(3, null), leaderAttacks.map { it.opponentRank })
        assertEquals(listOf(3, 0), leaderAttacks.map { it.rawStars })
        val elderAttacks = db.attackDao().getByWarMember(savedMembers[1].id)
        assertEquals(listOf(75), elderAttacks.map { it.destruction })
        assertEquals(listOf(1), elderAttacks.map { it.opponentRank })
        assertEquals(listOf(2), elderAttacks.map { it.rawStars })
        // 写路径忽略入参占位 warMemberId，一律回填插入后的真实 id（否则外键/详情都会错）。
        assertEquals(
            savedMembers.map { it.id },
            (leaderAttacks + elderAttacks).map { it.warMemberId }.distinct(),
        )
    }

    @Test
    fun `空成员列表保存得到零汇总`() = runBlocking {
        repository.saveWarEvent(TestData.warEvent(id = "evt-empty"), emptyList())

        val saved = db.warEventDao().getById("evt-empty")!!
        assertEquals(0, saved.clanTotalStars)
        assertEquals("0%", saved.clanTotalDestruction)
    }

    @Test
    fun `校验错误抛 WarEventValidationException 且不落库`() = runBlocking {
        val memberA = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberB = db.insertMember(TestData.member(canonicalName = "余味1"))
        val event = TestData.warEvent(id = "evt-dup-name")
        // 同场展示名重复：WarAggregateRules.validate 必须拦截（PRD FR-1.6）。
        val warMembers = listOf(
            TestData.withAttacks(
                TestData.warMember(event.id, memberA, rank = 1, rawName = "余味", playerName = "余味"),
            ),
            TestData.withAttacks(
                TestData.warMember(event.id, memberB, rank = 2, rawName = "余味1", playerName = "余味"),
            ),
        )

        val failure = runCatching { repository.saveWarEvent(event, warMembers) }.exceptionOrNull()

        assertTrue("期望校验异常，实际：${failure ?: "保存成功"}", failure is WarEventValidationException)
        assertTrue((failure as WarEventValidationException).violations.any { it.isError })
        assertNothingPersisted()
        assertEquals("校验失败不得影响已有身份", 2, db.rowCount("members"))
    }

    @Test
    fun `联赛出现第二个进攻槽位被校验拒绝`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-league", type = WarType.LEAGUE, round = 3)
        val warMembers = listOf(
            TestData.withAttacks(
                TestData.warMember(event.id, memberId, rank = 1),
                TestData.attack(order = 1, destruction = 100),
                TestData.attack(order = 2, destruction = 50),
            ),
        )

        val failure = runCatching { repository.saveWarEvent(event, warMembers) }.exceptionOrNull()

        assertTrue("联赛只有 1 个槽位", failure is WarEventValidationException)
        assertNothingPersisted()
    }

    @Test
    fun `externalKey 重复抛 DuplicateWarEventException 且不产生新数据`() = runBlocking {
        repository.saveWarEvent(TestData.warEvent(id = "evt-1"), emptyList())
        val duplicated = TestData.warEvent(id = "evt-2").copy(externalKey = "evt-1")

        val failure = runCatching { repository.saveWarEvent(duplicated, emptyList()) }.exceptionOrNull()

        assertTrue("期望重复事件异常，实际：${failure ?: "保存成功"}", failure is DuplicateWarEventException)
        assertEquals("evt-1", (failure as DuplicateWarEventException).externalKey)
        assertEquals(1, db.rowCount("war_events"))
        assertNull(db.warEventDao().getById("evt-2"))
    }

    @Test
    fun `第二条参战记录插入失败时整场回滚`() = runBlocking {
        val validMemberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-rollback")
        // 第二条记录引用不存在的成员身份：validate() 不检查存在性，由外键在写入时失败。
        val warMembers = listOf(
            TestData.withAttacks(
                TestData.warMember(event.id, validMemberId, rank = 1, rawName = "余味"),
                TestData.attack(order = 1, destruction = 100),
            ),
            TestData.withAttacks(
                TestData.warMember(event.id, memberId = 999_000L, rank = 2, rawName = "幽灵成员"),
            ),
        )

        val failure = runCatching { repository.saveWarEvent(event, warMembers) }.exceptionOrNull()

        assertNotNull("第二次插入必须失败", failure)
        assertFalse("这不是校验异常，而是事务中途的数据库失败", failure is WarEventValidationException)
        assertNothingPersisted()
    }

    private fun assertNothingPersisted() {
        assertEquals("事件不得残留", 0, db.rowCount("war_events"))
        assertEquals("参战记录不得残留", 0, db.rowCount("war_members"))
        assertEquals("进攻不得残留", 0, db.rowCount("attacks"))
    }
}
