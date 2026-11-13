package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.CsvExportRepositoryImpl
import com.cocwar.next.domain.model.Role
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CSV 导出的**快照读**路径（PRD FR-8.4）：[CsvExportRepositoryImpl] 注入 RoomDatabase 后，
 * 一次导出的多次查询必须整段跑在 `withTransaction` 里。
 *
 * 这里不断言并发时序（JVM 单测里构造真实交错写入不可靠），只锁两件能真实断言的事：
 * 1. 事务读路径本身可跑通、不吞数据、结果与单场读一致（防止 withTransaction 用法/上下文写错）；
 * 2. 读取仍是只读，不留下任何副作用。
 *
 * 说明：数据库门面是**必填**构造参数（不允许「省略后静默退化为顺序读」），
 * 因此这里与 `CsvExportRepositoryTest` 都显式注入 `db`——两条测试路径走的是同一条生产路径。
 */
@RunWith(AndroidJUnit4::class)
class CsvExportSnapshotReadTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: CsvExportRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = CsvExportRepositoryImpl(
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            rosterDao = db.rosterDao(),
            database = db,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `空库在事务读路径下返回空`() = runBlocking {
        assertTrue(repository.loadAllEvents().isEmpty())
        assertNull(repository.loadEvent("missing"))
    }

    @Test
    fun `全量读与单场读在事务里给出相同结果`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1", createdAt = TestData.MARCH_2026_START))
        val memberId = db.memberDao().insert(TestEntities.member(canonicalName = "余味"))
        val warMemberId = db.warMemberDao().insert(
            TestEntities.warMember(eventId = "evt-1", memberId = memberId, rank = 1),
        )
        db.attackDao().insert(TestEntities.attack(warMemberId = warMemberId, attackOrder = 1, destruction = 90))
        db.rosterDao().insert(TestEntities.rosterEntry(memberId = memberId, role = Role.ELDER.wireValue))

        val fromAll = repository.loadAllEvents().single()
        val single = requireNotNull(repository.loadEvent("evt-1"))

        assertEquals("全量与单场必须是同一份快照", fromAll, single)
        assertEquals(1, fromAll.members.size)
        assertEquals("余味", fromAll.members.single().name)
        assertEquals(Role.ELDER, fromAll.members.single().role)
        assertEquals(90, fromAll.members.single().attacks.single().destruction)
    }

    @Test
    fun `事务读不修改数据库`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-readonly"))
        val tables = listOf("war_events", "members", "war_members", "attacks", "roster_entries")
        val before = tables.map { table -> table to db.rowCount(table) }

        repository.loadAllEvents()
        repository.loadEvent("evt-readonly")

        assertEquals(before, tables.map { table -> table to db.rowCount(table) })
    }
}
