package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.model.WarType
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
 * 战报头部编辑测试（PRD FR-3.1 改名/改日期、FR-3.4 编辑进攻）。
 *
 * 两个必须钉死的口径：
 * - 标准 SAABBCC 名改名要同步 `type` / `round`；自定义名保留原值；
 * - 编辑进攻**不反推星数**，但汇总必须按 PRD 6.9 立即重算。
 */
@RunWith(AndroidJUnit4::class)
class WarEventEditTest {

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
    fun `标准名改名同步 type 与 round`() = runBlocking {
        seedWarEvent()

        repository.renameEvent("evt-1", "1260304")

        val renamed = db.warEventDao().getById("evt-1")!!
        assertEquals("1260304", renamed.name)
        assertEquals("league", renamed.type)
        assertEquals(4, renamed.round)

        // 再改回标准部落战名：round 必须回到 0（war ⇒ round = 0，PRD 4.2.1）。
        repository.renameEvent("evt-1", "0260302")
        val back = db.warEventDao().getById("evt-1")!!
        assertEquals("war", back.type)
        assertEquals(0, back.round)
        assertEquals("0260302", back.name)
    }

    @Test
    fun `自定义名改名保留原 type 与 round`() = runBlocking {
        seedWarEvent()
        db.insertEvent(
            TestData.warEvent(
                id = "league-2",
                createdAt = TestData.MARCH_2026_MID,
                type = WarType.LEAGUE,
                round = 2,
                name = "1260302",
            ),
        )

        repository.renameEvent("evt-1", "三月友谊赛")
        repository.renameEvent("league-2", "三月联赛")

        val war = db.warEventDao().getById("evt-1")!!
        assertEquals("三月友谊赛", war.name)
        assertEquals("war", war.type)
        assertEquals(0, war.round)
        val league = db.warEventDao().getById("league-2")!!
        assertEquals("三月联赛", league.name)
        assertEquals("league", league.type)
        assertEquals(2, league.round)
    }

    @Test
    fun `空白战报名被拒绝且数据不变`() = runBlocking {
        seedWarEvent()

        val failure = runCatching { repository.renameEvent("evt-1", "   ") }.exceptionOrNull()

        assertTrue("期望拒绝空白名", failure is IllegalArgumentException)
        val event = db.warEventDao().getById("evt-1")!!
        assertEquals("0260301", event.name)
        assertEquals("war", event.type)
        assertEquals(0, event.round)
    }

    @Test
    fun `改日期后归档月份随之变化`() = runBlocking {
        seedWarEvent()

        repository.updateEventDate("evt-1", TestData.APRIL_2026_START)

        assertEquals(TestData.APRIL_2026_START, db.warEventDao().getById("evt-1")!!.createdAt)
        assertTrue(
            "3 月不再包含该场",
            repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 3).first().isEmpty(),
        )
        assertEquals(
            listOf("evt-1"),
            repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 4).first().map { it.id },
        )
        // 只改日期，其它业务字段不动。
        val event = db.warEventDao().getById("evt-1")!!
        assertEquals("0260301", event.name)
        assertEquals(5, event.clanTotalStars)
    }

    @Test
    fun `非法日期被拒绝且数据不变`() = runBlocking {
        seedWarEvent()

        assertTrue(runCatching { repository.updateEventDate("evt-1", 0L) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.updateEventDate("evt-1", -1L) }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(TestData.MARCH_2026_START, db.warEventDao().getById("evt-1")!!.createdAt)
    }

    @Test
    fun `编辑进攻重算汇总且不反推星数`() = runBlocking {
        seedWarEvent()
        val attackA1 = attackId(eventId = "evt-1", rank = 1, order = 1)
        val attackB1 = attackId(eventId = "evt-1", rank = 2, order = 1)
        assertEquals("75.0%", db.warEventDao().getById("evt-1")!!.clanTotalDestruction)

        repository.updateAttack(attackA1, destruction = 80, opponentRank = 2)

        val updated = db.attackDao().getById(attackA1)!!
        assertEquals(80, updated.destruction)
        assertEquals(2, updated.opponentRank)
        assertEquals("rawStars 不受编辑影响", 3, updated.rawStars)

        val unchangedB = db.attackDao().getById(attackB1)!!
        assertEquals(50, unchangedB.destruction)
        assertEquals(5, unchangedB.opponentRank)

        val event = db.warEventDao().getById("evt-1")!!
        // 成员星数合计来自游戏显示值：编辑摧毁率不反推星数（PRD FR-3.4 / 4.7）。
        assertEquals(5, event.clanTotalStars)
        // 已使用进攻 80 / 50 ⇒ 均值 65.0。
        assertEquals("65.0%", event.clanTotalDestruction)
        assertEquals(listOf(3, 2), db.warMemberDao().getByEvent("evt-1").map { it.totalStars })
    }

    @Test
    fun `进攻改成空刀后汇总按已使用进攻重算`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-empty")
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(event.id, memberId, rank = 1, totalStars = 3),
                    TestData.attack(order = 1, destruction = 100),
                ),
            ),
        )
        val attackId = attackId(eventId = "evt-empty", rank = 1, order = 1)
        assertEquals("100.0%", db.warEventDao().getById("evt-empty")!!.clanTotalDestruction)

        repository.updateAttack(attackId, destruction = 0, opponentRank = null)

        val saved = db.attackDao().getById(attackId)!!
        assertEquals(0, saved.destruction)
        assertNull(saved.opponentRank)
        val edited = db.warEventDao().getById("evt-empty")!!
        assertEquals("无已使用进攻 ⇒ 0%", "0%", edited.clanTotalDestruction)
        assertEquals("星数保持不变", 3, edited.clanTotalStars)
    }

    @Test
    fun `进攻越界取值被拒绝且数据不变`() = runBlocking {
        seedWarEvent()
        val attackA1 = attackId(eventId = "evt-1", rank = 1, order = 1)

        assertTrue(runCatching { repository.updateAttack(attackA1, 101, 1) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.updateAttack(attackA1, -1, 1) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.updateAttack(attackA1, 80, 0) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.updateAttack(attackA1, 80, 51) }.exceptionOrNull() is IllegalArgumentException)

        val saved = db.attackDao().getById(attackA1)!!
        assertEquals(100, saved.destruction)
        assertEquals(1, saved.opponentRank)
        assertEquals("75.0%", db.warEventDao().getById("evt-1")!!.clanTotalDestruction)
    }

    @Test
    fun `编辑不存在的进攻被拒绝`() = runBlocking {
        seedWarEvent()

        val failure = runCatching {
            repository.updateAttack(999_000L, destruction = 10, opponentRank = 1)
        }.exceptionOrNull()

        assertTrue("期望拒绝未知进攻", failure is IllegalArgumentException)
        assertEquals("75.0%", db.warEventDao().getById("evt-1")!!.clanTotalDestruction)
    }

    /**
     * 固定 fixture：两成员部落战。
     * 成员 1（rank 1，3 星）：进攻 1 = 100%/对手 1/原始 3 星，进攻 2 = 空刀占位；
     * 成员 2（rank 2，2 星）：进攻 1 = 50%/对手 5/原始 2 星。
     * 汇总：Σ totalStars = 5，已使用进攻均值 = (100 + 50) / 2 = 75.0 → "75.0%"。
     */
    private suspend fun seedWarEvent() {
        val memberA = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberB = db.insertMember(TestData.member(canonicalName = "余味1"))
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
                    TestData.attack(order = 2, destruction = 0, rawStars = 0),
                ),
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberB,
                        rank = 2,
                        rawName = "余味1",
                        playerName = "余味1",
                        totalStars = 2,
                    ),
                    TestData.attack(order = 1, destruction = 50, opponentRank = 5, rawStars = 2),
                ),
            ),
        )
    }

    private suspend fun attackId(eventId: String, rank: Int, order: Int): Long {
        val warMember = db.warMemberDao().getByEvent(eventId).single { it.rank == rank }
        return db.attackDao().getByWarMember(warMember.id).single { it.attackOrder == order }.id
    }
}