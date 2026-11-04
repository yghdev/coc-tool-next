package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.IdentityCommandRepositoryImpl
import com.cocwar.next.data.repository.IdentityRepositoryImpl
import com.cocwar.next.domain.identity.IdentityOperationType
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.repository.MemberIdentityNotFoundException
import com.cocwar.next.domain.repository.MemberMergeConflictException
import com.cocwar.next.domain.repository.MemberNameOccupiedException
import com.cocwar.next.domain.repository.RosterChoiceRequiredException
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
 * 身份写路径：全局改名（FR-6.6）与全局合并（FR-6.7）测试。
 *
 * 合并规则逐条锁定：同场冲突拒绝、双方在册必须选择、joinedAt 取较早、
 * sortOrder 不冲突、source 删除但历史 rawName/playerName 不改、操作记录写入、失败整体回滚。
 */
@RunWith(AndroidJUnit4::class)
class IdentityCommandRepositoryTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: IdentityCommandRepositoryImpl
    private lateinit var identityRepository: IdentityRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = IdentityCommandRepositoryImpl(
            database = db,
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
            warMemberDao = db.warMemberDao(),
            memberOperationDao = db.memberOperationDao(),
        )
        identityRepository = IdentityRepositoryImpl(
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
            warMemberDao = db.warMemberDao(),
            memberOperationDao = db.memberOperationDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `改名只改 canonicalName 且历史展示名不动并写操作记录`() = runBlocking {
        val memberId = insertMember("余味")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        insertWarMember("evt-1", memberId, rank = 1, playerName = "余味2", rawName = "余味")
        insertWarMember("evt-2", memberId, rank = 1, playerName = "余味", rawName = "余味")

        val result = repository.renameMember(memberId, "  新名字  ", NOW)

        assertEquals("新名字", result.member.canonicalName)
        assertEquals("新名字", db.memberDao().getById(memberId)!!.canonicalName)
        val warMembers = db.warMemberDao().getAllOrdered()
        assertEquals("历史 rawName 不得被改名追溯修改", listOf("余味", "余味"), warMembers.map { it.rawName })
        assertEquals(listOf("余味2", "余味"), warMembers.map { it.playerName })

        val operation = identityRepository.observeOperations().first().single()
        assertEquals(IdentityOperationType.RENAME, operation.type)
        assertEquals(memberId, operation.sourceMemberId)
        assertEquals("余味", operation.sourceName)
        assertEquals(memberId, operation.targetMemberId)
        assertEquals("新名字", operation.targetName)
        assertEquals(2, operation.affectedWarRecords)
        assertEquals(NOW, operation.createdAt)
    }

    @Test
    fun `改名到已被占用的名字被拒绝且数据不变`() = runBlocking {
        val memberId = insertMember("余味")
        insertMember("余味1")

        val failure = runCatching { repository.renameMember(memberId, "余味1", NOW) }.exceptionOrNull()

        assertTrue(
            "期望 MemberNameOccupiedException，实际：${failure ?: "改名成功"}",
            failure is MemberNameOccupiedException,
        )
        assertEquals("余味1", (failure as MemberNameOccupiedException).name)
        assertEquals("余味", db.memberDao().getById(memberId)!!.canonicalName)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `改名成员不存在抛异常`() = runBlocking {
        val failure = runCatching { repository.renameMember(999_000L, "新名", NOW) }.exceptionOrNull()

        assertTrue(failure is MemberIdentityNotFoundException)
        assertEquals(999_000L, (failure as MemberIdentityNotFoundException).memberId)
    }

    @Test
    fun `改名空白拒绝且同名幂等不写记录`() = runBlocking {
        val memberId = insertMember("余味")

        assertTrue(
            runCatching { repository.renameMember(memberId, "   ", NOW) }.exceptionOrNull() is IllegalArgumentException,
        )
        val unchanged = repository.renameMember(memberId, "余味", NOW)
        assertEquals("余味", unchanged.member.canonicalName)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `合并无交集时记录迁移到目标且 source 消失`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertEvent("evt-1", TestData.MARCH_2026_START, "0260301")
        insertEvent("evt-2", TestData.MARCH_2026_MID, "0260302")
        insertEvent("evt-3", TestData.MARCH_2026_START + 5_000L, "0260303")
        insertWarMember("evt-1", source, rank = 1, playerName = "余味", rawName = "余味")
        insertWarMember("evt-2", source, rank = 1, playerName = "余味", rawName = "余味")
        insertWarMember("evt-3", target, rank = 1, playerName = "余味1", rawName = "余味1")

        val result = repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)

        assertEquals(target, result.target.id)
        assertEquals(2, result.transferredWarRecords)
        assertNull("source Member 必须删除", db.memberDao().getById(source))
        assertEquals(1, db.rowCount("members"))
        val warMembers = db.warMemberDao().getAllOrdered()
        assertEquals("全部参战记录改挂 target", listOf(target, target, target), warMembers.map { it.memberId })
        assertEquals("历史 rawName 不变", listOf("余味", "余味", "余味1"), warMembers.map { it.rawName })
        assertEquals(3, db.warMemberDao().countByMemberId(target))

        val operation = identityRepository.observeOperations().first().single()
        assertEquals(IdentityOperationType.MERGE, operation.type)
        assertEquals(source, operation.sourceMemberId)
        assertEquals("余味", operation.sourceName)
        assertEquals(target, operation.targetMemberId)
        assertEquals("余味1", operation.targetName)
        assertEquals(2, operation.affectedWarRecords)
        assertEquals(NOW, operation.createdAt)
    }

    @Test
    fun `合并双方都在册选择目标时保留目标角色且 joinedAt 取较早`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(source, Role.ELDER, joinedAt = TestData.MARCH_2026_MID, sortOrder = 4096)
        insertRoster(target, Role.LEADER, joinedAt = TestData.MARCH_2026_START, sortOrder = 1024)

        repository.mergeMembers(source, target, keepRosterOf = KeepRoster.TARGET, now = NOW)

        val entry = requireNotNull(db.rosterDao().getEntry(target))
        assertEquals("保留目标的角色", "leader", entry.role)
        assertEquals("保留目标的排序", 1024, entry.sortOrder)
        assertEquals("joinedAt 取两者较早", TestData.MARCH_2026_START, entry.joinedAt)
        assertNull("source 在册记录必须删除", db.rosterDao().getEntry(source))
        assertEquals(1, db.rosterDao().countAll())
    }

    @Test
    fun `合并双方都在册选择来源时保留来源角色与排序且 joinedAt 取较早`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(source, Role.ELDER, joinedAt = TestData.MARCH_2026_MID, sortOrder = 4096)
        insertRoster(target, Role.LEADER, joinedAt = TestData.MARCH_2026_START, sortOrder = 1024)

        repository.mergeMembers(source, target, keepRosterOf = KeepRoster.SOURCE, now = NOW)

        val entry = requireNotNull(db.rosterDao().getEntry(target))
        assertEquals("保留来源的角色", "elder", entry.role)
        assertEquals("保留来源的排序", 4096, entry.sortOrder)
        assertEquals(TestData.MARCH_2026_START, entry.joinedAt)
        assertNull(db.rosterDao().getEntry(source))
        assertEquals(1, db.rosterDao().countAll())
    }

    @Test
    fun `合并只有来源在册时把在册记录迁到目标`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(source, Role.ELDER, joinedAt = TestData.MARCH_2026_START, sortOrder = 2048)

        repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)

        val entry = requireNotNull(db.rosterDao().getEntry(target))
        assertEquals("elder", entry.role)
        assertEquals(TestData.MARCH_2026_START, entry.joinedAt)
        assertEquals(2048, entry.sortOrder)
        assertNull(db.rosterDao().getEntry(source))
        assertEquals(1, db.rosterDao().countAll())
    }

    @Test
    fun `合并只有目标在册时不动其记录`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(target, Role.LEADER, joinedAt = TestData.MARCH_2026_MID, sortOrder = 1024)

        repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)

        val entry = requireNotNull(db.rosterDao().getEntry(target))
        assertEquals("leader", entry.role)
        assertEquals(TestData.MARCH_2026_MID, entry.joinedAt)
        assertEquals(1024, entry.sortOrder)
        assertEquals(1, db.rosterDao().countAll())
    }

    @Test
    fun `合并双方都不在册时不新增在册记录`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")

        repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)

        assertEquals(0, db.rosterDao().countAll())
        assertNull(db.memberDao().getById(source))
    }

    @Test
    fun `合并同场冲突被拒绝且数据一字不动`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertEvent("evt-shared", TestData.MARCH_2026_START, "0260301")
        insertWarMember("evt-shared", source, rank = 1, playerName = "余味")
        insertWarMember("evt-shared", target, rank = 2, playerName = "余味1")
        insertRoster(source, Role.MEMBER, TestData.MARCH_2026_START, 1024)

        val failure = runCatching {
            repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)
        }.exceptionOrNull()

        assertTrue(
            "期望 MemberMergeConflictException，实际：${failure ?: "合并成功"}",
            failure is MemberMergeConflictException,
        )
        assertEquals(listOf("0260301"), (failure as MemberMergeConflictException).eventNames)
        assertEquals("身份不得被删除", 2, db.rowCount("members"))
        assertEquals(listOf(source, target), db.warMemberDao().getAllOrdered().map { it.memberId })
        assertTrue(db.rosterDao().getEntry(source) != null)
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `合并双方都在册但未选择保留哪条被拒绝且数据不变`() = runBlocking {
        val source = insertMember("余味")
        val target = insertMember("余味1")
        insertRoster(source, Role.ELDER, TestData.MARCH_2026_MID, 4096)
        insertRoster(target, Role.LEADER, TestData.MARCH_2026_START, 1024)

        val failure = runCatching {
            repository.mergeMembers(source, target, keepRosterOf = null, now = NOW)
        }.exceptionOrNull()

        assertTrue(
            "期望 RosterChoiceRequiredException，实际：${failure ?: "合并成功"}",
            failure is RosterChoiceRequiredException,
        )
        assertEquals(2, db.rowCount("members"))
        assertEquals(2, db.rosterDao().countAll())
        assertEquals(0, db.memberOperationDao().countAll())
    }

    @Test
    fun `合并自己或用不存在的身份被拒绝`() = runBlocking {
        val memberId = insertMember("余味")

        assertTrue(
            runCatching { repository.mergeMembers(memberId, memberId, null, NOW) }
                .exceptionOrNull() is IllegalArgumentException,
        )
        assertTrue(
            runCatching { repository.mergeMembers(999_000L, memberId, null, NOW) }
                .exceptionOrNull() is MemberIdentityNotFoundException,
        )
        assertTrue(
            runCatching { repository.mergeMembers(memberId, 999_000L, null, NOW) }
                .exceptionOrNull() is MemberIdentityNotFoundException,
        )
        assertEquals(1, db.rowCount("members"))
        assertEquals(0, db.memberOperationDao().countAll())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertEvent(eventId: String, createdAt: Long, name: String) {
        db.insertEvent(TestData.warEvent(id = eventId, createdAt = createdAt, name = name))
    }

    private suspend fun insertWarMember(
        eventId: String,
        memberId: Long,
        rank: Int,
        playerName: String,
        rawName: String = playerName,
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    ): Long = db.warMemberDao().insert(
        TestEntities.warMember(
            eventId = eventId,
            memberId = memberId,
            rank = rank,
            rawName = rawName,
            playerName = playerName,
            linkStatus = linkStatus.wireValue,
        ),
    )

    private suspend fun insertRoster(memberId: Long, role: Role, joinedAt: Long?, sortOrder: Int) {
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberId,
                role = role.wireValue,
                joinedAt = joinedAt,
                sortOrder = sortOrder,
            ),
        )
    }

    private companion object {
        const val NOW: Long = 1_800_000_000_000L
    }
}
