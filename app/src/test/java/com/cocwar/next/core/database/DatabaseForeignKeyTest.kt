package com.cocwar.next.core.database

import android.database.sqlite.SQLiteConstraintException
import androidx.test.ext.junit.runners.AndroidJUnit4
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
 * 外键行为测试（PRD 4.2.6 / 4.8）。
 *
 * - 删战报 ⇒ 级联删参战记录 ⇒ 级联删进攻，但 **Member 与在册记录保留**；
 * - 删有历史的 Member ⇒ 外键 RESTRICT 拒绝（「不允许删有历史的身份」）；
 * - 删成员 ⇒ 在册记录 CASCADE 删除（离队只是删在册条目，PRD 4.8）。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseForeignKeyTest {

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
    fun `删除战报级联删除参战记录与进攻且保留成员`() = runBlocking {
        val eventId = "evt-1"
        val memberId = seedMember("余味")
        db.warEventDao().insert(TestEntities.warEvent(id = eventId))
        val warMemberId = db.warMemberDao().insert(
            TestEntities.warMember(eventId, memberId, rank = 1, playerName = "余味"),
        )
        db.attackDao().insert(TestEntities.attack(warMemberId, attackOrder = 1, destruction = 100))
        db.attackDao().insert(TestEntities.attack(warMemberId, attackOrder = 2, destruction = 60))

        db.warEventDao().deleteById(eventId)

        assertEquals(0, db.rowCount("war_events"))
        assertEquals(0, db.rowCount("war_members"))
        assertEquals(0, db.rowCount("attacks"))
        assertEquals("删战报不得删掉成员身份（PRD 4.8）", 1, db.rowCount("members"))
    }

    @Test
    fun `删除仍有历史战报的成员被 RESTRICT 拒绝`() = runBlocking {
        val eventId = "evt-1"
        val memberId = seedMember("余味")
        db.warEventDao().insert(TestEntities.warEvent(id = eventId))
        db.warMemberDao().insert(TestEntities.warMember(eventId, memberId))

        val failure = runCatching { db.memberDao().deleteById(memberId) }.exceptionOrNull()

        assertTrue("期望外键 RESTRICT 拒绝删除，实际：${failure ?: "删除成功"}", failure is SQLiteConstraintException)
        assertEquals(1, db.rowCount("members"))
    }

    @Test
    fun `删除没有历史的成员成功`() = runBlocking {
        val memberId = seedMember("余味")
        assertEquals(1, db.memberDao().deleteById(memberId))
        assertEquals(0, db.rowCount("members"))
    }

    @Test
    fun `删除成员级联删除在册记录`() = runBlocking {
        val memberId = seedMember("余味")
        db.rosterDao().insert(TestEntities.rosterEntry(memberId, role = "elder", sortOrder = 1024))

        db.memberDao().deleteById(memberId)

        assertEquals(0, db.rowCount("roster_entries"))
        assertEquals(0, db.rowCount("members"))
    }

    @Test
    fun `插入参战记录引用不存在的成员被拒绝`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1"))
        val failure = runCatching {
            db.warMemberDao().insert(TestEntities.warMember("evt-1", memberId = 999_000L))
        }.exceptionOrNull()
        assertTrue("期望外键拒绝，实际：${failure ?: "写入成功"}", failure is SQLiteConstraintException)
        assertEquals(0, db.rowCount("war_members"))
    }

    @Test
    fun `插入参战记录引用不存在的战报被拒绝`() = runBlocking {
        val memberId = seedMember("余味")
        val failure = runCatching {
            db.warMemberDao().insert(TestEntities.warMember("missing-event", memberId))
        }.exceptionOrNull()
        assertTrue("期望外键拒绝，实际：${failure ?: "写入成功"}", failure is SQLiteConstraintException)
        assertEquals(0, db.rowCount("war_members"))
    }

    @Test
    fun `插入进攻引用不存在的参战记录被拒绝`() = runBlocking {
        val failure = runCatching {
            db.attackDao().insert(TestEntities.attack(warMemberId = 999_000L))
        }.exceptionOrNull()
        assertTrue("期望外键拒绝，实际：${failure ?: "写入成功"}", failure is SQLiteConstraintException)
        assertEquals(0, db.rowCount("attacks"))
    }

    private suspend fun seedMember(canonicalName: String): Long =
        db.memberDao().insert(TestEntities.member(canonicalName = canonicalName))
}
