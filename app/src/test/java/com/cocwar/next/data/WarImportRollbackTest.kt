package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.WarImportRepositoryImpl
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.ImportCommitException
import com.cocwar.next.domain.repository.MemberNameConflictException
import com.cocwar.next.domain.repository.WarEventValidationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 导入失败路径测试（PRD FR-1.6 / 8.2 / RL-15）。
 *
 * 这是全产品最容易坏的位置之一：**多表写入的事务边界**。
 * 断言的是「失败后五张表一条都不多」，而不是只断言异常类型。
 */
@RunWith(AndroidJUnit4::class)
class WarImportRollbackTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: WarImportRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = WarImportRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `联赛行带两个进攻槽位被聚合校验拒绝且整体回滚`() = runBlocking {
        val rows = listOf(
            ImportTestData.row(
                rank = 1,
                rawName = "余味",
                attacks = listOf(
                    ImportTestData.attack(order = 1, destruction = 100),
                    ImportTestData.attack(order = 2, destruction = 50),
                ),
            ),
        )

        val failure = runCatching {
            repository.commitImport(ImportTestData.request(type = WarType.LEAGUE, rows = rows))
        }.exceptionOrNull()

        assertTrue("期望校验异常，实际：${failure ?: "保存成功"}", failure is WarEventValidationException)
        assertTrue((failure as WarEventValidationException).violations.any { it.isError })
        assertNothingPersisted()
        assertEquals("失败不得新建身份", 0, db.rowCount("members"))
        assertEquals("失败不得写花名册", 0, db.rowCount("roster_entries"))
    }

    @Test
    fun `同一身份在一场出现两次被拒绝且整体回滚`() = runBlocking {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味"))
        val rows = listOf(
            ImportTestData.row(
                rank = 1,
                rawName = "余味",
                identity = ImportIdentityChoice.Existing(memberId),
            ),
            ImportTestData.row(
                rank = 2,
                rawName = "余味的小号",
                playerName = "余味的小号",
                identity = ImportIdentityChoice.Existing(memberId),
            ),
        )

        val failure = runCatching { repository.commitImport(ImportTestData.request(rows = rows)) }
            .exceptionOrNull()

        assertTrue("一个真实成员不能一场出现两次", failure is WarEventValidationException)
        assertNothingPersisted()
        assertEquals("已存在身份不受影响", 1, db.rowCount("members"))
        assertEquals("失败不得把该身份写进在册", 0, db.rowCount("roster_entries"))
    }

    @Test
    fun `新成员重名被拒绝且之前新建的身份一起回滚`() = runBlocking {
        db.insertMember(TestData.member(canonicalName = "丙"))
        val rows = listOf(
            ImportTestData.row(rank = 1, rawName = "甲"),
            ImportTestData.row(rank = 2, rawName = "丙"),
        )

        val failure = runCatching { repository.commitImport(ImportTestData.request(rows = rows)) }
            .exceptionOrNull()

        assertTrue("期望重名异常，实际：${failure ?: "保存成功"}", failure is MemberNameConflictException)
        assertEquals("丙", (failure as MemberNameConflictException).canonicalName)
        assertEquals("先插入的「甲」必须随事务回滚", 1, db.rowCount("members"))
        assertNothingPersisted()
        assertEquals(0, db.rowCount("roster_entries"))
    }

    @Test
    fun `引用不存在的已有身份整体拒绝`() = runBlocking {
        val rows = listOf(
            ImportTestData.row(
                rank = 1,
                rawName = "幽灵成员",
                identity = ImportIdentityChoice.Existing(999_000L),
            ),
        )

        val failure = runCatching { repository.commitImport(ImportTestData.request(rows = rows)) }
            .exceptionOrNull()

        assertTrue("期望导入失败，实际：${failure ?: "保存成功"}", failure is ImportCommitException)
        assertNothingPersisted()
        assertEquals(0, db.rowCount("members"))
        assertEquals(0, db.rowCount("roster_entries"))
    }

    @Test
    fun `导入失败不影响既有战报与在册数据`() = runBlocking {
        val oldMemberId = db.insertMember(TestData.member(canonicalName = "老成员"))
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = oldMemberId,
                role = Role.LEADER.wireValue,
                joinedAt = TestData.MARCH_2026_START,
                sortOrder = 1024,
            ),
        )
        db.insertEvent(TestData.warEvent(id = "old-event"))
        val rows = listOf(ImportTestData.row(rank = 1, rawName = "老成员"))

        runCatching { repository.commitImport(ImportTestData.request(rows = rows)) }

        assertEquals(1, db.rowCount("war_events"))
        assertEquals(1, db.rowCount("members"))
        val entry = db.rosterDao().getEntry(oldMemberId)!!
        assertEquals(Role.LEADER.wireValue, entry.role)
        assertEquals(1024, entry.sortOrder)
    }

    @Test
    fun `RL-15 同名三人导入按 memberId 隔离且原始名保留`() = runBlocking {
        // 原始数据：余味, 余味, 余味1；按 4.6.1 消歧后展示名为 余味 / 余味2 / 余味1。
        val rows = listOf(
            ImportTestData.row(rank = 1, rawName = "余味", playerName = "余味", totalStars = 3),
            ImportTestData.row(rank = 2, rawName = "余味", playerName = "余味2", totalStars = 2),
            ImportTestData.row(rank = 3, rawName = "余味1", playerName = "余味1", totalStars = 1),
        )

        val result = repository.commitImport(ImportTestData.request(rows = rows))

        val members = db.warMemberDao().getByEvent(result.eventId)
        assertEquals(3, members.size)
        assertEquals(listOf("余味", "余味", "余味1"), members.map { it.rawName })
        assertEquals(listOf("余味", "余味2", "余味1"), members.map { it.playerName })
        assertEquals(
            "同场三条记录必须指向三个不同身份（RL-15）",
            3,
            members.map { it.memberId }.distinct().size,
        )
        assertEquals(
            listOf("余味", "余味2", "余味1"),
            members.map { db.memberDao().getById(it.memberId)!!.canonicalName },
        )
        assertEquals(listOf(3, 2, 1), members.map { it.totalStars })
        val roster = db.rosterDao().observeAll().first()
        assertEquals(3, roster.size)
        assertEquals(
            "三条在册记录对应三个身份",
            3,
            roster.map { it.entry.memberId }.distinct().size,
        )
        assertNotEquals(members[0].memberId, members[1].memberId)
        assertNotEquals(members[1].memberId, members[2].memberId)
    }

    @Test
    fun `请求契约在进入事务前拒绝重复展示名`() = runBlocking {
        val rows = listOf(
            ImportTestData.row(rank = 1, rawName = "余味", playerName = "余味"),
            ImportTestData.row(rank = 2, rawName = "余味1", playerName = "余味"),
        )

        val failure = runCatching { repository.commitImport(ImportTestData.request(rows = rows)) }
            .exceptionOrNull()

        assertTrue("请求契约必须拒绝同场重名", failure is IllegalArgumentException)
        assertNothingPersisted()
        assertEquals(0, db.rowCount("members"))
    }

    private fun assertNothingPersisted() {
        assertEquals("事件不得残留", 0, db.rowCount("war_events"))
        assertEquals("参战记录不得残留", 0, db.rowCount("war_members"))
        assertEquals("进攻不得残留", 0, db.rowCount("attacks"))
    }
}
