package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarType
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 按月 / 类型的**事件详情聚合 Flow** 测试（M2 统计与联赛赛季的数据底座）。
 *
 * 锁住的行为：
 * - 一次读全月：事件 createdAt 升序（同时间按 id 稳定）、成员 rank 升序、进攻 order 升序；
 * - 只含指定 type / 东八区月份窗口（左闭右开），空月份返回空列表且不回落；
 * - 三张表任一张变化都会重新发射聚合结果（Flow 响应性）。
 */
@RunWith(AndroidJUnit4::class)
class WarEventDetailsAggregateTest {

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
    fun `多事件按 createdAt 升序且同一时间按 id 稳定`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "b-evt", createdAt = TestData.MARCH_2026_MID),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "a-evt", createdAt = TestData.MARCH_2026_MID),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "early-evt", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )

        val details = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).first()

        assertEquals(
            listOf("early-evt", "a-evt", "b-evt"),
            details.map { it.event.id },
        )
        assertEquals(
            "同一 createdAt 必须稳定升序",
            listOf("a-evt", "b-evt"),
            details.drop(1).map { it.event.id },
        )
    }

    @Test
    fun `成员按 rank 升序且进攻按 order 升序`() = runBlocking {
        val memberA = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberB = db.insertMember(TestData.member(canonicalName = "余味1"))
        val event = TestData.warEvent(id = "evt-order", createdAt = TestData.MARCH_2026_START)
        // 写入顺序刻意打乱：rank 2 先、rank 1 后；进攻 order 2 先、order 1 后。
        repository.saveWarEvent(
            event,
            listOf(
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
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberA,
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        totalStars = 3,
                    ),
                    TestData.attack(order = 2, destruction = 0, rawStars = null),
                    TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 3),
                ),
            ),
        )

        val detail = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).first().single()

        assertEquals(event.id, detail.event.id)
        assertEquals("0260301", detail.event.name)
        assertEquals(5, detail.event.clanTotalStars)
        assertEquals("已使用进攻 100/50 ⇒ 75.0%", "75.0%", detail.event.clanTotalDestruction)
        assertEquals(listOf(1, 2), detail.members.map { it.warMember.rank })
        assertEquals(listOf("余味", "余味1"), detail.members.map { it.warMember.playerName })
        assertEquals(listOf(1, 2), detail.members[0].attacks.map { it.order })
        assertEquals(listOf(100, 0), detail.members[0].attacks.map { it.destruction })
        assertEquals(listOf(1, null), detail.members[0].attacks.map { it.opponentRank })
        assertEquals(listOf(50), detail.members[1].attacks.map { it.destruction })
    }

    @Test
    fun `类型过滤互不串场且联赛仍是一刀`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val warEvent = TestData.warEvent(id = "war-evt", createdAt = TestData.MARCH_2026_START)
        repository.saveWarEvent(
            warEvent,
            listOf(TestData.withAttacks(TestData.warMember(warEvent.id, memberId, rank = 1))),
        )
        val leagueEvent = TestData.warEvent(
            id = "league-evt",
            createdAt = TestData.MARCH_2026_MID,
            type = WarType.LEAGUE,
            round = 2,
            name = "1260302",
        )
        repository.saveWarEvent(
            leagueEvent,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(leagueEvent.id, memberId, rank = 1),
                    TestData.attack(order = 1, destruction = 80, opponentRank = 2, rawStars = 2),
                ),
            ),
        )

        val warDetails = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).first()
        val leagueDetails = repository.observeEventDetailsByTypeAndMonth(WarType.LEAGUE, 2026, 3).first()

        assertEquals(listOf("war-evt"), warDetails.map { it.event.id })
        assertEquals(listOf("league-evt"), leagueDetails.map { it.event.id })
        val leagueRow = leagueDetails.single().members.single()
        assertEquals(2, leagueDetails.single().event.round)
        assertEquals(1, leagueRow.attacks.size)
        assertEquals(80, leagueRow.attacks.single().destruction)
    }

    @Test
    fun `UTC+8 月份窗口左闭右开`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "feb-evt", createdAt = TestData.FEBRUARY_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "mar-start", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "mar-last", createdAt = TestData.MARCH_2026_END - 1),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "apr-start", createdAt = TestData.MARCH_2026_END),
            emptyList(),
        )

        val march = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).first()
        assertEquals(listOf("mar-start", "mar-last"), march.map { it.event.id })

        val april = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 4).first()
        assertEquals(listOf("apr-start"), april.map { it.event.id })

        val february = repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 2).first()
        assertEquals(listOf("feb-evt"), february.map { it.event.id })
    }

    @Test
    fun `空月份返回空列表而不回落到有数据月份`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "mar-evt", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )

        assertTrue(repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 7).first().isEmpty())
        assertTrue(repository.observeEventDetailsByTypeAndMonth(WarType.LEAGUE, 2026, 3).first().isEmpty())
    }

    @Test
    fun `Flow 响应性 新增与删除后重新发射聚合`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-flow", createdAt = TestData.MARCH_2026_START)

        repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).test {
            assertTrue("空月份初始发射必须是空列表", awaitItem().isEmpty())

            repository.saveWarEvent(
                event,
                listOf(
                    TestData.withAttacks(
                        TestData.warMember(event.id, memberId, rank = 1, totalStars = 3),
                        TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 3),
                    ),
                ),
            )
            val inserted = awaitUntil { details ->
                details.size == 1 && details.single().members.size == 1
            }
            assertEquals("evt-flow", inserted.single().event.id)
            assertEquals(3, inserted.single().event.clanTotalStars)

            repository.deleteEvent(event.id)
            awaitUntil { details -> details.isEmpty() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `Flow 响应性 编辑进攻后聚合重新发射`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-attack", createdAt = TestData.MARCH_2026_START)
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(event.id, memberId, rank = 1, totalStars = 2),
                    TestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 2),
                ),
            ),
        )
        val attackId = db.attackDao().getByWarMember(
            db.warMemberDao().getByEvent(event.id).single().id,
        ).single().id

        repository.observeEventDetailsByTypeAndMonth(WarType.WAR, 2026, 3).test {
            val initial = awaitUntil { details -> details.size == 1 }
            assertEquals(100, initial.single().members.single().attacks.single().destruction)

            repository.updateAttack(attackId, destruction = 50, opponentRank = 7)
            val updated = awaitUntil { details ->
                details.size == 1 &&
                    details.single().members.single().attacks.single().destruction == 50
            }
            assertEquals(7, updated.single().members.single().attacks.single().opponentRank)
            assertEquals("编辑进攻不反推星数", 2, updated.single().event.clanTotalStars)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** 一次写入可能触发三路 Flow 的多次发射：等到满足断言条件的那一次。 */
    private suspend fun ReceiveTurbine<List<WarEventDetail>>.awaitUntil(
        predicate: (List<WarEventDetail>) -> Boolean,
    ): List<WarEventDetail> {
        repeat(MAX_EMISSIONS) {
            val details = awaitItem()
            if (predicate(details)) return details
        }
        error("等待 10 次发射后仍未得到期望的聚合结果")
    }

    private companion object {
        const val MAX_EMISSIONS: Int = 10
    }

    @Test
    fun `查重签名按同类型同日返回成员原始名`() = runBlocking {
        val offset = ZoneOffset.ofHours(8)
        val day = LocalDate.of(2026, 3, 15).atTime(12, 0).toInstant(offset).toEpochMilli()
        val memberA = db.insertMember(TestData.member(canonicalName = "甲"))
        val memberB = db.insertMember(TestData.member(canonicalName = "乙"))
        repository.saveWarEvent(
            TestData.warEvent(id = "same-day-war", createdAt = day, name = "0260315"),
            listOf(
                TestData.withAttacks(
                    TestData.warMember("same-day-war", memberA, rank = 1, rawName = "甲"),
                ),
                TestData.withAttacks(
                    TestData.warMember("same-day-war", memberB, rank = 2, rawName = "乙"),
                ),
            ),
        )
        repository.saveWarEvent(
            TestData.warEvent(
                id = "same-day-league",
                createdAt = day,
                type = WarType.LEAGUE,
                name = "1260315",
            ),
            listOf(
                TestData.withAttacks(
                    TestData.warMember("same-day-league", memberA, rank = 1, rawName = "甲"),
                ),
            ),
        )
        repository.saveWarEvent(
            TestData.warEvent(
                id = "other-day-war",
                createdAt = day - 2L * 24 * 60 * 60 * 1000,
                name = "0260313",
            ),
            listOf(
                TestData.withAttacks(
                    TestData.warMember("other-day-war", memberB, rank = 1, rawName = "乙"),
                ),
            ),
        )

        val signatures = repository.findEventSignaturesOnDay(WarType.WAR, day)

        assertEquals(listOf("same-day-war"), signatures.map { it.eventId })
        assertEquals(setOf("甲", "乙"), signatures.single().memberRawNames)
        assertEquals(day, signatures.single().createdAt)
    }
}