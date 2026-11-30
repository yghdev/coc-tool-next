package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 同名成员身份隔离测试（PRD 4.6 / 6.4 / RL-15 / 8.3「身份关联有隔离测试」）。
 *
 * 锁住的行为：**名称不是身份**。同名成员各自持有不同 `Member`，
 * 统计与详情一律按 `memberId` 区分，不按名字合并；`rawName` 永远保留原值。
 */
@RunWith(AndroidJUnit4::class)
class IdentityIsolationTest {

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
    fun `同名成员在不同场次按 memberId 区分不合并`() = runBlocking {
        val memberYuwei = db.insertMember(TestData.member(canonicalName = "余味", key = "uuid-a"))
        val memberYuwei1 = db.insertMember(TestData.member(canonicalName = "余味1", key = "uuid-b"))
        val firstEvent = TestData.warEvent(id = "evt-a", createdAt = TestData.MARCH_2026_START)
        val secondEvent = TestData.warEvent(id = "evt-b", createdAt = TestData.MARCH_2026_MID)

        repository.saveWarEvent(
            firstEvent,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(firstEvent.id, memberYuwei, rank = 1, rawName = "余味", playerName = "余味"),
                    TestData.attack(order = 1, destruction = 100),
                ),
            ),
        )
        repository.saveWarEvent(
            secondEvent,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(secondEvent.id, memberYuwei1, rank = 1, rawName = "余味1", playerName = "余味1"),
                    TestData.attack(order = 1, destruction = 80),
                ),
            ),
        )

        val firstDetail = requireNotNull(repository.observeEventDetail(firstEvent.id).first())
        val secondDetail = requireNotNull(repository.observeEventDetail(secondEvent.id).first())
        val firstWarMember = firstDetail.members.single().warMember
        val secondWarMember = secondDetail.members.single().warMember

        assertEquals(memberYuwei, firstWarMember.memberId)
        assertEquals(memberYuwei1, secondWarMember.memberId)
        assertNotEquals("同名/近名成员必须是两条独立身份", firstWarMember.memberId, secondWarMember.memberId)
        assertEquals("余味", firstWarMember.rawName)
        assertEquals("余味1", secondWarMember.rawName)
        assertEquals(2, db.rowCount("members"))
        assertEquals(2, db.rowCount("war_members"))
    }

    @Test
    fun `同场两个同名成员各自保留原始名且展示名不碰撞`() = runBlocking {
        val memberFirst = db.insertMember(TestData.member(canonicalName = "余味", key = "uuid-first"))
        val memberSecond = db.insertMember(TestData.member(canonicalName = "余味1", key = "uuid-second"))
        val event = TestData.warEvent(id = "evt-same-field")

        // 两个人原始名字都叫「余味」；第二次出现按 4.6.1 消歧为「余味1」。
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(event.id, memberFirst, rank = 1, rawName = "余味", playerName = "余味"),
                ),
                TestData.withAttacks(
                    TestData.warMember(event.id, memberSecond, rank = 2, rawName = "余味", playerName = "余味1"),
                ),
            ),
        )

        val detail = requireNotNull(repository.observeEventDetail(event.id).first())

        assertEquals(2, detail.members.size)
        assertEquals(
            listOf("余味", "余味"),
            detail.members.map { it.warMember.rawName },
        )
        assertEquals(
            listOf("余味", "余味1"),
            detail.members.map { it.warMember.playerName },
        )
        assertEquals(
            listOf(memberFirst, memberSecond),
            detail.members.map { it.warMember.memberId },
        )
    }

    @Test
    fun `同一身份不能在同一场出现两次`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-dup-identity")

        val failure = runCatching {
            repository.saveWarEvent(
                event,
                listOf(
                    TestData.withAttacks(
                        TestData.warMember(event.id, memberId, rank = 1, rawName = "余味", playerName = "余味"),
                    ),
                    TestData.withAttacks(
                        TestData.warMember(event.id, memberId, rank = 2, rawName = "余味", playerName = "余味2"),
                    ),
                ),
            )
        }.exceptionOrNull()

        assertTrue(
            "同一身份在一场里出现两次必须被拒绝，实际：${failure ?: "保存成功"}",
            failure is com.cocwar.next.domain.repository.WarEventValidationException,
        )
        assertEquals(0, db.rowCount("war_events"))
        assertEquals(0, db.rowCount("war_members"))
    }

    @Test
    fun `同名成员统计按 memberId 各自独立`() = runBlocking {
        val memberYuwei = db.insertMember(TestData.member(canonicalName = "余味", key = "uuid-a"))
        val memberYuwei1 = db.insertMember(TestData.member(canonicalName = "余味1", key = "uuid-b"))
        val event = TestData.warEvent(id = "evt-agg")

        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberYuwei,
                        rank = 1,
                        rawName = "余味",
                        playerName = "余味",
                        totalStars = 3,
                    ),
                ),
                TestData.withAttacks(
                    TestData.warMember(
                        event.id,
                        memberYuwei1,
                        rank = 2,
                        rawName = "余味1",
                        playerName = "余味1",
                        totalStars = 2,
                    ),
                ),
            ),
        )

        val detail = requireNotNull(repository.observeEventDetail(event.id).first())

        assertNotNull(db.memberDao().getById(memberYuwei))
        assertNotNull(db.memberDao().getById(memberYuwei1))
        assertEquals(
            mapOf(memberYuwei to 3, memberYuwei1 to 2),
            detail.members.associate { it.warMember.memberId to it.warMember.totalStars },
        )
        // Σ 有效贡献按 memberId 相加 = 5，不能因为同名合并成一行（PRD 6.4）。
        assertEquals(5, detail.event.clanTotalStars)
    }
}