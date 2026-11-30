package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 战报读取路径测试（PRD FR-2.1 / 6.5 / 6.10 / FR-3.3）。
 *
 * 重点是「排序」与「月份窗口」这两类改错了也不会报错、只会静默显示错的逻辑。
 */
@RunWith(AndroidJUnit4::class)
class WarEventRepositoryQueryTest {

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
    fun `事件列表按 createdAt 倒序`() = runBlocking {
        repository.saveWarEvent(TestData.warEvent(id = "evt-mid", createdAt = TestData.MARCH_2026_MID), emptyList())
        repository.saveWarEvent(TestData.warEvent(id = "evt-old", createdAt = TestData.MARCH_2026_START), emptyList())
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-oldest", createdAt = TestData.FEBRUARY_2026_START),
            emptyList(),
        )

        val events = repository.observeEvents().first()

        assertEquals(listOf("evt-mid", "evt-old", "evt-oldest"), events.map { it.id })
    }

    @Test
    fun `月份窗口左闭右开`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-feb", createdAt = TestData.FEBRUARY_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-mar-start", createdAt = TestData.MARCH_2026_START),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-mar-last", createdAt = TestData.MARCH_2026_END - 1),
            emptyList(),
        )
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-apr-start", createdAt = TestData.MARCH_2026_END),
            emptyList(),
        )

        val marchEvents = repository.observeEventsInMonth(2026, 3).first()
        assertEquals(listOf("evt-mar-last", "evt-mar-start"), marchEvents.map { it.id })

        val aprilEvents = repository.observeEventsInMonth(2026, 4).first()
        assertEquals(listOf("evt-apr-start"), aprilEvents.map { it.id })

        val februaryEvents = repository.observeEventsInMonth(2026, 2).first()
        assertEquals(listOf("evt-feb"), februaryEvents.map { it.id })
    }

    @Test
    fun `空月份返回空列表而不是回落到有数据的月份`() = runBlocking {
        repository.saveWarEvent(TestData.warEvent(id = "evt-mar", createdAt = TestData.MARCH_2026_START), emptyList())
        assertTrue(repository.observeEventsInMonth(2026, 7).first().isEmpty())
    }

    @Test
    fun `计数 Flow 在保存后发射新值`() = runBlocking {
        repository.observeEventCount().test {
            assertEquals(0, awaitItem())
            repository.saveWarEvent(TestData.warEvent(id = "evt-1"), emptyList())
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `详情成员按 rank 升序且进攻齐全`() = runBlocking {
        val memberYuwei = db.insertMember(TestData.member(canonicalName = "余味"))
        val memberYuwei1 = db.insertMember(TestData.member(canonicalName = "余味1"))
        val memberYuwei2 = db.insertMember(TestData.member(canonicalName = "余味2"))
        val event = TestData.warEvent(id = "evt-detail")
        // 写入顺序刻意打乱（rank 3 → 1 → 2，进攻 2 → 1），读取必须按 PRD 6.5 排序。
        val warMembers = listOf(
            TestData.withAttacks(
                TestData.warMember(event.id, memberYuwei2, rank = 3, rawName = "余味2", playerName = "余味2"),
                TestData.attack(order = 1, destruction = 40),
            ),
            TestData.withAttacks(
                TestData.warMember(event.id, memberYuwei, rank = 1, rawName = "余味", playerName = "余味"),
                TestData.attack(order = 2, destruction = 60),
                TestData.attack(order = 1, destruction = 100),
            ),
            TestData.withAttacks(
                TestData.warMember(event.id, memberYuwei1, rank = 2, rawName = "余味1", playerName = "余味1"),
            ),
        )

        repository.saveWarEvent(event, warMembers)
        val detail = repository.observeEventDetail(event.id).first()

        assertNotNull(detail)
        val members = requireNotNull(detail).members
        assertEquals(listOf(1, 2, 3), members.map { it.warMember.rank })
        assertEquals(listOf("余味", "余味1", "余味2"), members.map { it.warMember.playerName })
        assertEquals(listOf(1, 2), members[0].attacks.map { it.order })
        assertEquals(listOf(100, 60), members[0].attacks.map { it.destruction })
        assertTrue("未出刀的成员没有进攻行", members[1].attacks.isEmpty())
        assertEquals(40, members[2].attacks.single().destruction)
        assertEquals(0, detail.event.clanTotalStars)
        // 已使用进攻 100 / 60 / 40 的均值 = 66.666… → "%.1f%%" = "66.7%"（PRD 6.9）。
        assertEquals("66.7%", detail.event.clanTotalDestruction)
    }

    @Test
    fun `详情不存在时发射 null`() = runBlocking {
        assertNull(repository.observeEventDetail("missing-event").first())
    }

    @Test
    fun `删除战报级联删除且保留成员`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-del")
        repository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(
                    TestData.warMember(event.id, memberId, rank = 1),
                    TestData.attack(order = 1, destruction = 100),
                ),
            ),
        )

        repository.deleteEvent(event.id)

        assertNull(repository.observeEventDetail(event.id).first())
        assertEquals(0, db.rowCount("war_events"))
        assertEquals(0, db.rowCount("war_members"))
        assertEquals(0, db.rowCount("attacks"))
        assertEquals("删战报不得删掉成员身份（PRD 4.8）", 1, db.rowCount("members"))
    }

    @Test
    fun `按 externalKey 查询命中与未命中`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-1").copy(externalKey = "backup-event-id"),
            emptyList(),
        )

        val found = repository.getByExternalKey("backup-event-id")

        assertNotNull(found)
        assertEquals("evt-1", found!!.id)
        assertEquals("backup-event-id", found.externalKey)
        assertNull(repository.getByExternalKey("missing-event"))
    }
}