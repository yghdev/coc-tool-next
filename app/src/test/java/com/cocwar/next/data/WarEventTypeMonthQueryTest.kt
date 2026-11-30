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
 * 按类型 + 东八区自然月的列表查询与一次性详情快照测试
 * （PRD FR-2.1 / FR-2.2 / 6.5 / 6.10）。
 *
 * 锁住两类「改错了也不报错、只会静默显示错」的行为：
 * ① 月份窗口必须是固定 UTC+8 的左闭右开区间；② 详情成员顺序必须就是 `rank`。
 */
@RunWith(AndroidJUnit4::class)
class WarEventTypeMonthQueryTest {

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
    fun `按类型与月份筛选互不串场`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "war-start", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "war-mid", createdAt = TestData.MARCH_2026_MID),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(
                id = "league-march",
                createdAt = TestData.MARCH_2026_MID,
                type = WarType.LEAGUE,
                round = 2,
                name = "1260302",
            ),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "war-april", createdAt = TestData.APRIL_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(
                id = "league-feb",
                createdAt = TestData.FEBRUARY_2026_START,
                type = WarType.LEAGUE,
                round = 1,
                name = "1260201",
            ),
            emptyList(),
        )

        val marchWar = repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 3).first()
        assertEquals("按 createdAt 倒序", listOf("war-mid", "war-start"), marchWar.map { it.id })

        val marchLeague = repository.observeEventsByTypeAndMonth(WarType.LEAGUE, 2026, 3).first()
        assertEquals(listOf("league-march"), marchLeague.map { it.id })

        val aprilWar = repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 4).first()
        assertEquals(listOf("war-april"), aprilWar.map { it.id })

        val febLeague = repository.observeEventsByTypeAndMonth(WarType.LEAGUE, 2026, 2).first()
        assertEquals(listOf("league-feb"), febLeague.map { it.id })
    }

    @Test
    fun `月份窗口固定东八区且左闭右开`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "march-last", createdAt = TestData.MARCH_2026_END - 1),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "april-first", createdAt = TestData.MARCH_2026_END),
            emptyList(),
        )

        val march = repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 3).first()
        assertEquals("右边界属于下个月", listOf("march-last"), march.map { it.id })

        val april = repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 4).first()
        assertEquals("左边界属于本月", listOf("april-first"), april.map { it.id })
    }

    @Test
    fun `空月份返回空列表而不是回落到有数据的月份`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "war-march", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )

        assertTrue(repository.observeEventsByTypeAndMonth(WarType.WAR, 2026, 7).first().isEmpty())
        assertTrue(repository.observeEventsByTypeAndMonth(WarType.LEAGUE, 2026, 3).first().isEmpty())
    }

    @Test
    fun `getEventDetail 成员按 rank 升序进攻按 order 升序`() = runBlocking {
        val memberFirst = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberSecond = db.insertMember(TestData.member(canonicalName = "余味1"))
        val event = TestData.warEvent(id = "evt-detail")
        // 写入顺序刻意打乱：rank 2 → 1，进攻 2 → 1；读取必须按 PRD 6.5 还原游戏行序。
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberSecond,
                        rank = 2,
                        rawName = "余味1",
                        playerName = "余味1",
                        totalStars = 2,
                    ),
                    TestData.attack(order = 1, destruction = 50),
                ),
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberFirst,
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        totalStars = 3,
                    ),
                    TestData.attack(order = 2, destruction = 60),
                    TestData.attack(order = 1, destruction = 100),
                ),
            ),
        )

        val detail = requireNotNull(repository.getEventDetail(event.id))

        assertEquals(event.id, detail.event.id)
        assertEquals("0260301", detail.event.name)
        assertEquals(5, detail.event.clanTotalStars)
        assertEquals("70.0%", detail.event.clanTotalDestruction)
        assertEquals(listOf(1, 2), detail.members.map { it.warMember.rank })
        assertEquals(listOf("余味", "余味1"), detail.members.map { it.warMember.playerName })
        assertEquals(listOf("余味", "余味1"), detail.members.map { it.warMember.rawName })
        assertEquals(listOf(memberFirst, memberSecond), detail.members.map { it.warMember.memberId })
        assertEquals(listOf(1, 2), detail.members[0].attacks.map { it.order })
        assertEquals(listOf(100, 60), detail.members[0].attacks.map { it.destruction })
        assertEquals(listOf(50), detail.members[1].attacks.map { it.destruction })
    }

    @Test
    fun `getEventDetail 不存在时返回 null`() = runBlocking {
        assertNull(repository.getEventDetail("missing-event"))
    }
}