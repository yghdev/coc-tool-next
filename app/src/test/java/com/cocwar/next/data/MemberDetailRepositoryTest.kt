package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.MemberDetailRepositoryImpl
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 成员详情只读查询测试（PRD FR-6.5）。
 *
 * 关键口径：入册时间未知时用「首次参战」兜底（min 关联战报 createdAt，跨类型一起算），
 * 两者都没有则为 null；pending 只统计本成员自己的待确认参战记录。
 */
@RunWith(AndroidJUnit4::class)
class MemberDetailRepositoryTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: MemberDetailRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = MemberDetailRepositoryImpl(
            database = db,
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
            warMemberDao = db.warMemberDao(),
            warEventDao = db.warEventDao(),
            attackDao = db.attackDao(),
            defaultDispatcher = Dispatchers.Default,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `成员不存在返回 null`() = runBlocking {
        assertNull(repository.getDetail(999_000L))
    }

    @Test
    fun `成员详情包含在册快照与参战统计`() = runBlocking {
        val memberId = insertMember("余味")
        insertRosterEntry(
            memberId = memberId,
            role = Role.CO_LEADER,
            joinedAt = TestData.MARCH_2026_START,
            sortOrder = 3072,
        )
        insertWarRecord(
            eventId = "war-1",
            memberId = memberId,
            createdAt = TestData.MARCH_2026_START,
            rank = 1,
            linkStatus = LinkStatus.PENDING,
        )
        insertWarRecord(
            eventId = "war-2",
            memberId = memberId,
            createdAt = TestData.MARCH_2026_MID,
            rank = 2,
        )

        val detail = requireNotNull(repository.getDetail(memberId))

        assertEquals(memberId, detail.member.id)
        assertEquals("余味", detail.member.canonicalName)
        assertEquals("key-余味", detail.member.key)
        val entry = requireNotNull(detail.rosterEntry)
        assertEquals(Role.CO_LEADER, entry.role)
        assertEquals(TestData.MARCH_2026_START, entry.joinedAt)
        assertEquals(3072, entry.sortOrder)
        assertEquals(2, detail.warRecordCount)
        assertEquals("首次参战取最早一场", TestData.MARCH_2026_START, detail.firstWarCreatedAt)
        assertEquals(1, detail.pendingWarRecordCount)
    }

    @Test
    fun `离队成员在册为 null 且入册时间用首次参战兜底`() = runBlocking {
        val memberId = insertMember("已离队")
        insertWarRecord(
            eventId = "war-leave",
            memberId = memberId,
            createdAt = TestData.MARCH_2026_MID,
        )

        val detail = requireNotNull(repository.getDetail(memberId))

        assertNull("离队 = 没有在册记录", detail.rosterEntry)
        assertEquals(1, detail.warRecordCount)
        assertEquals(TestData.MARCH_2026_MID, detail.firstWarCreatedAt)
        assertEquals(0, detail.pendingWarRecordCount)
    }

    @Test
    fun `无参战记录时首战为 null 且计数为零`() = runBlocking {
        val memberId = insertMember("新入册")
        insertRosterEntry(memberId, Role.MEMBER, joinedAt = null, sortOrder = 1024)

        val detail = requireNotNull(repository.getDetail(memberId))

        assertNotNull(detail.rosterEntry)
        assertNull("入册时间未知且无参战 ⇒ 暂无记录，不猜", detail.rosterEntry!!.joinedAt)
        assertNull(detail.firstWarCreatedAt)
        assertEquals(0, detail.warRecordCount)
        assertEquals(0, detail.pendingWarRecordCount)
    }

    @Test
    fun `pending 计数只统计本成员`() = runBlocking {
        val memberA = insertMember("待确认成员")
        val memberB = insertMember("已确认成员")
        insertWarRecord(
            eventId = "war-shared",
            memberId = memberA,
            createdAt = TestData.MARCH_2026_START,
            rank = 1,
            playerName = "余味",
            linkStatus = LinkStatus.PENDING,
        )
        insertWarRecord(
            eventId = "war-shared",
            memberId = memberB,
            createdAt = TestData.MARCH_2026_START,
            rank = 2,
            playerName = "余味1",
        )

        val detailA = requireNotNull(repository.getDetail(memberA))
        val detailB = requireNotNull(repository.getDetail(memberB))

        assertEquals(1, detailA.pendingWarRecordCount)
        assertEquals(0, detailB.pendingWarRecordCount)
        assertEquals(1, detailA.warRecordCount)
        assertEquals(1, detailB.warRecordCount)
    }

    @Test
    fun `首次参战跨类型取最早 createdAt`() = runBlocking {
        val memberId = insertMember("双类型成员")
        insertWarRecord(
            eventId = "league-first",
            memberId = memberId,
            createdAt = TestData.MARCH_2026_START,
            type = WarType.LEAGUE,
            round = 1,
            name = "1260301",
        )
        insertWarRecord(
            eventId = "war-later",
            memberId = memberId,
            createdAt = TestData.MARCH_2026_MID,
        )

        val detail = requireNotNull(repository.getDetail(memberId))

        assertEquals(2, detail.warRecordCount)
        assertEquals("联赛场次也参与首次参战推导", TestData.MARCH_2026_START, detail.firstWarCreatedAt)
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertRosterEntry(
        memberId: Long,
        role: Role,
        joinedAt: Long?,
        sortOrder: Int,
    ) {
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberId,
                role = role.wireValue,
                joinedAt = joinedAt,
                sortOrder = sortOrder,
            ),
        )
    }

    private suspend fun insertWarRecord(
        eventId: String,
        memberId: Long,
        createdAt: Long,
        type: WarType = WarType.WAR,
        round: Int = if (type == WarType.WAR) 0 else 1,
        name: String = if (type == WarType.WAR) "0260301" else "1260301",
        rank: Int = 1,
        playerName: String = "余味",
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    ) {
        // 同一事件可能被多名成员共用：只在首次插入。
        if (db.warEventDao().getById(eventId) == null) {
            db.insertEvent(
                TestData.warEvent(
                    id = eventId,
                    createdAt = createdAt,
                    type = type,
                    round = round,
                    name = name,
                ),
            )
        }
        db.warMemberDao().insert(
            TestEntities.warMember(
                eventId = eventId,
                memberId = memberId,
                rank = rank,
                playerName = playerName,
                rawName = playerName,
                linkStatus = linkStatus.wireValue,
            ),
        )
    }
}
