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
 * 取值域兜底测试（PRD 4.2.6 / 6.8 / RL-4）。
 *
 * Room 注解无法声明 CHECK，取值域由 [DatabaseConstraints] 的 BEFORE INSERT/UPDATE
 * 触发器 + `RAISE(ABORT)` 拦截；这里逐条把**越界值**写进真库，断言数据库自己拒绝，
 * 而不是靠领域层恰好没构造出非法值。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseCheckConstraintTest {

    private lateinit var db: WarToolDatabase

    @Before
    fun setUp() {
        db = TestDatabase.create()
    }

    @After
    fun tearDown() {
        db.close()
    }

    // ---------------- war_events（PRD 4.2.1） ----------------

    @Test
    fun `war_events type 非法值被拒绝`() = runBlocking {
        assertWriteRejected { db.warEventDao().insert(TestEntities.warEvent(type = "clanWar")) }
    }

    @Test
    fun `war_events war 类型 round 非 0 被拒绝`() = runBlocking {
        assertWriteRejected { db.warEventDao().insert(TestEntities.warEvent(type = "war", round = 1)) }
    }

    @Test
    fun `war_events league 类型 round 为 0 被拒绝`() = runBlocking {
        assertWriteRejected { db.warEventDao().insert(TestEntities.warEvent(type = "league", round = 0)) }
    }

    @Test
    fun `war_events league 类型 round 超过 7 被拒绝`() = runBlocking {
        assertWriteRejected { db.warEventDao().insert(TestEntities.warEvent(type = "league", round = 8)) }
    }

    @Test
    fun `war_events clanTotalStars 为负被拒绝`() = runBlocking {
        assertWriteRejected { db.warEventDao().insert(TestEntities.warEvent(clanTotalStars = -1)) }
    }

    @Test
    fun `war_events UPDATE 同样被触发器校验`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent())
        val stored = db.warEventDao().getById("evt-1")!!
        assertWriteRejected { db.warEventDao().update(stored.copy(type = "clanWar")) }
        assertEquals("被拒绝的 UPDATE 不得改动数据", "war", db.warEventDao().getById("evt-1")!!.type)
    }

    // ---------------- war_members（PRD 4.2.3） ----------------

    @Test
    fun `war_members rank 为 0 被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), rank = 0))
        }
    }

    @Test
    fun `war_members totalStars 为负被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), totalStars = -1))
        }
    }

    @Test
    fun `war_members rawName 为空被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), rawName = ""))
        }
    }

    @Test
    fun `war_members playerName 为空被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), playerName = ""),
            )
        }
    }

    @Test
    fun `war_members roleSnapshot 非法值被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), roleSnapshot = "viceLeader"),
            )
        }
    }

    @Test
    fun `war_members linkStatus 非法值被拒绝`() = runBlocking {
        assertWriteRejected {
            db.warMemberDao().insert(
                TestEntities.warMember(eventId = seedEvent(), memberId = seedMember(), linkStatus = "garbage"),
            )
        }
    }

    // ---------------- attacks（PRD 4.2.4，列名 attack_order） ----------------

    @Test
    fun `attacks destruction 超过 100 被拒绝`() = runBlocking {
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = seedWarMember(), destruction = 101))
        }
    }

    @Test
    fun `attacks destruction 为负被拒绝`() = runBlocking {
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = seedWarMember(), destruction = -1))
        }
    }

    @Test
    fun `attacks rawStars 为 4 被拒绝`() = runBlocking {
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = seedWarMember(), rawStars = 4))
        }
    }

    @Test
    fun `attacks opponentRank 为 0 被拒绝`() = runBlocking {
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = seedWarMember(), opponentRank = 0))
        }
    }

    @Test
    fun `attacks attack_order 超出 1 到 2 被拒绝`() = runBlocking {
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = seedWarMember(), attackOrder = 3))
        }
    }

    @Test
    fun `attacks UPDATE 同样被触发器校验`() = runBlocking {
        val warMemberId = seedWarMember()
        db.attackDao().insert(TestEntities.attack(warMemberId = warMemberId, destruction = 50))
        assertWriteRejected {
            db.openHelper.writableDatabase.execSQL(
                "UPDATE attacks SET destruction = 101 WHERE war_member_id = ?",
                arrayOf(warMemberId),
            )
        }
        assertEquals(
            "被拒绝的 UPDATE 不得改动数据",
            50,
            db.attackDao().getByWarMember(warMemberId).single().destruction,
        )
    }

    // ---------------- roster_entries（PRD 4.2.5） ----------------

    @Test
    fun `roster_entries role 非法值被拒绝`() = runBlocking {
        assertWriteRejected {
            db.rosterDao().insert(TestEntities.rosterEntry(memberId = seedMember(), role = "owner", sortOrder = 1024))
        }
    }

    @Test
    fun `roster_entries sortOrder 为负被拒绝`() = runBlocking {
        assertWriteRejected {
            db.rosterDao().insert(TestEntities.rosterEntry(memberId = seedMember(), role = "member", sortOrder = -1024))
        }
    }

    @Test
    fun `约束拒绝后数据库仍可继续写入`() = runBlocking {
        val warMemberId = seedWarMember()
        assertWriteRejected {
            db.attackDao().insert(TestEntities.attack(warMemberId = warMemberId, destruction = 101))
        }
        db.attackDao().insert(TestEntities.attack(warMemberId = warMemberId, destruction = 100))
        assertEquals(1, db.rowCount("attacks"))
    }

    // ---------------- 辅助 ----------------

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

    private suspend fun seedMember(canonicalName: String = "余味"): Long =
        db.memberDao().insert(TestEntities.member(canonicalName = canonicalName))

    private suspend fun seedWarMember(
        eventId: String = "evt-1",
        rank: Int = 1,
    ): Long {
        seedEvent(eventId)
        val memberId = seedMember()
        return db.warMemberDao().insert(TestEntities.warMember(eventId, memberId, rank))
    }


}
