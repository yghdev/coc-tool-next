package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.RosterRepositoryImpl
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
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
 * 花名册仓储测试（PRD 4.2.5 / 4.2.6 / FR-6.2 / 6.5）。
 *
 * `sortOrder` 用间隔 1024 分配（空表从 1024 起，不重排全表）；
 * 花名册是 `RosterEntry ⋈ Member`，读出来必须同时带上身份字段。
 */
@RunWith(AndroidJUnit4::class)
class RosterRepositoryTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: RosterRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = RosterRepositoryImpl(database = db, rosterDao = db.rosterDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `空花名册从间隔起点开始分配`() = runBlocking {
        assertEquals(RosterRepositoryImpl.SORT_ORDER_GAP, repository.allocateNextSortOrder())
    }

    @Test
    fun `按当前最大 sortOrder 加间隔分配`() = runBlocking {
        val first = db.insertMember(TestData.member(canonicalName = "余味"))
        val second = db.insertMember(TestData.member(canonicalName = "余味1"))
        repository.upsertEntry(RosterEntry(memberId = first, role = Role.LEADER, sortOrder = 1024))
        repository.upsertEntry(RosterEntry(memberId = second, role = Role.MEMBER, sortOrder = 5120))

        assertEquals(5120 + RosterRepositoryImpl.SORT_ORDER_GAP, repository.allocateNextSortOrder())
    }

    @Test
    fun `upsert 新增与更新在册记录`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味", key = "uuid-余味"))
        val entry = RosterEntry(
            memberId = memberId,
            role = Role.MEMBER,
            joinedAt = TestData.MARCH_2026_START,
            sortOrder = 1024,
        )

        repository.upsertEntry(entry)
        assertEquals(entry, repository.getEntry(memberId))

        val updated = entry.copy(role = Role.ELDER, joinedAt = TestData.MARCH_2026_MID)
        repository.upsertEntry(updated)

        val reloaded = repository.getEntry(memberId)
        assertEquals(Role.ELDER, reloaded!!.role)
        assertEquals(TestData.MARCH_2026_MID, reloaded.joinedAt)
        assertEquals(1024, reloaded.sortOrder)
        assertEquals(1, db.rowCount("roster_entries"))
    }

    @Test
    fun `花名册联表读取身份与在册字段`() = runBlocking {
        val memberYuwei = db.insertMember(TestData.member(canonicalName = "余味", key = "uuid-余味"))
        val memberYuwei1 = db.insertMember(TestData.member(canonicalName = "余味1", key = "uuid-余味1"))
        repository.upsertEntry(
            RosterEntry(memberId = memberYuwei, role = Role.ELDER, joinedAt = null, sortOrder = 2048),
        )
        repository.upsertEntry(
            RosterEntry(memberId = memberYuwei1, role = Role.LEADER, joinedAt = TestData.MARCH_2026_MID, sortOrder = 1024),
        )

        val roster = repository.observeRoster().first()

        // DAO 按 sort_order 升序返回（职位等级排序由上层按 Role.order 处理，PRD 6.5）。
        assertEquals(listOf("余味1", "余味"), roster.map { it.member.canonicalName })
        val leader = roster[0]
        assertEquals(memberYuwei1, leader.member.id)
        assertEquals("uuid-余味1", leader.member.key)
        assertEquals(Role.LEADER, leader.entry.role)
        assertEquals(TestData.MARCH_2026_MID, leader.entry.joinedAt)
        assertEquals(1024, leader.entry.sortOrder)
        assertEquals(leader.member.id, leader.entry.memberId)
        val elder = roster[1]
        assertEquals(memberYuwei, elder.member.id)
        assertEquals(Role.ELDER, elder.entry.role)
        assertNull("入册时间未知时必须是 null，不猜（PRD 4.2.5）", elder.entry.joinedAt)
    }

    @Test
    fun `观察在册计数随写入更新`() = runBlocking {
        repository.observeRosterCount().test {
            assertEquals(0, awaitItem())
            val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
            repository.upsertEntry(RosterEntry(memberId = memberId, role = Role.MEMBER, sortOrder = 1024))
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `删除在册记录保留成员身份`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        repository.upsertEntry(RosterEntry(memberId = memberId, role = Role.MEMBER, sortOrder = 1024))

        repository.deleteEntry(memberId)

        assertNull(repository.getEntry(memberId))
        assertTrue(repository.observeRoster().first().isEmpty())
        assertEquals("离队只删在册条目，Member 与历史保留（PRD 4.8）", 1, db.rowCount("members"))
    }
}
