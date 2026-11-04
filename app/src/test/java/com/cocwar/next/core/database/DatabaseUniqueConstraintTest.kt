package com.cocwar.next.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.data.TestData
import com.cocwar.next.data.TestDatabase
import com.cocwar.next.data.TestEntities
import com.cocwar.next.data.rowCount
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 唯一约束测试（PRD 4.2.6 约束汇总表）。
 *
 * 逐条验证：`externalKey`、`Member.key`、`Member.canonicalName`、
 * `(eventId, rank)`、`(eventId, playerName)`、`(eventId, memberId)`、
 * `(warMemberId, order)`、`sortOrder` 冲突时**数据库自己拒绝写入**。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseUniqueConstraintTest {

    private lateinit var db: WarToolDatabase

    @Before
    fun setUp() {
        db = TestDatabase.create()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `war_events externalKey 重复被拒绝`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1"))
        assertWriteRejected {
            db.warEventDao().insert(TestEntities.warEvent(id = "evt-2", externalKey = "evt-1"))
        }
        assertEquals(1, db.rowCount("war_events"))
    }

    @Test
    fun `members key 重复被拒绝`() = runBlocking {
        db.memberDao().insert(TestEntities.member(canonicalName = "余味", key = "uuid-1"))
        assertWriteRejected {
            db.memberDao().insert(TestEntities.member(canonicalName = "余味1", key = "uuid-1"))
        }
        assertEquals(1, db.rowCount("members"))
    }

    @Test
    fun `members canonicalName 重复被拒绝`() = runBlocking {
        db.memberDao().insert(TestEntities.member(canonicalName = "余味", key = "uuid-1"))
        assertWriteRejected {
            db.memberDao().insert(TestEntities.member(canonicalName = "余味", key = "uuid-2"))
        }
        assertEquals(1, db.rowCount("members"))
    }

    @Test
    fun `war_members 同场 rank 重复被拒绝`() = runBlocking {
        val eventId = seedEvent()
        val firstMember = seedMember("余味")
        val secondMember = seedMember("余味1")
        db.warMemberDao().insert(TestEntities.warMember(eventId, firstMember, rank = 1))
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId, secondMember, rank = 1, playerName = "余味1"),
            )
        }
        assertEquals(1, db.rowCount("war_members"))
    }

    @Test
    fun `war_members 同场 playerName 重复被拒绝`() = runBlocking {
        val eventId = seedEvent()
        val firstMember = seedMember("余味")
        val secondMember = seedMember("余味1")
        db.warMemberDao().insert(TestEntities.warMember(eventId, firstMember, rank = 1, playerName = "余味"))
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId, secondMember, rank = 2, playerName = "余味"),
            )
        }
        assertEquals(1, db.rowCount("war_members"))
    }

    @Test
    fun `war_members 同场 memberId 重复被拒绝`() = runBlocking {
        val eventId = seedEvent()
        val memberId = seedMember("余味")
        db.warMemberDao().insert(TestEntities.warMember(eventId, memberId, rank = 1, playerName = "余味"))
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId, memberId, rank = 2, playerName = "余味2"),
            )
        }
        assertEquals(1, db.rowCount("war_members"))
    }

    @Test
    fun `attacks 同一参战记录 attack_order 重复被拒绝`() = runBlocking {
        val warMemberId = seedWarMember()
        db.attackDao().insert(TestEntities.attack(warMemberId, attackOrder = 1, destruction = 100))
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId, attackOrder = 1, destruction = 50))
        }
        assertEquals(1, db.rowCount("attacks"))
    }

    @Test
    fun `roster_entries sortOrder 重复被拒绝`() = runBlocking {
        val firstMember = seedMember("余味")
        val secondMember = seedMember("余味1")
        db.rosterDao().insert(TestEntities.rosterEntry(firstMember, sortOrder = 1024))
        assertWriteRejected {
            db.rosterDao().insert(TestEntities.rosterEntry(secondMember, sortOrder = 1024))
        }
        assertEquals(1, db.rowCount("roster_entries"))
    }

    @Test
    fun `不同场次可以复用相同 rank 与同名`() = runBlocking {
        val memberId = seedMember("余味")
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1"))
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-2", createdAt = TestData.MARCH_2026_MID))
        db.warMemberDao().insert(TestEntities.warMember("evt-1", memberId, rank = 1, playerName = "余味"))
        db.warMemberDao().insert(
            TestEntities.warMember("evt-2", memberId, rank = 1, playerName = "余味"),
        )
        assertEquals(2, db.rowCount("war_members"))
    }

    private suspend fun assertWriteRejected(block: suspend () -> Unit) {
        val failure = runCatching { block() }.exceptionOrNull()
        assertTrue(
            "期望数据库拒绝写入，但实际：${failure ?: "写入成功"}",
            failure is SQLiteConstraintException,
        )
    }

    private suspend fun seedEvent(id: String = "evt-1"): String {
        db.warEventDao().insert(TestEntities.warEvent(id = id))
        return id
    }

    private suspend fun seedMember(canonicalName: String): Long =
        db.memberDao().insert(TestEntities.member(canonicalName = canonicalName))

    private suspend fun seedWarMember(): Long {
        val eventId = seedEvent()
        val memberId = seedMember("余味")
        return db.warMemberDao().insert(TestEntities.warMember(eventId, memberId))
    }
}
