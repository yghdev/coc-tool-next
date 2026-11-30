package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.data.repository.RosterCommandRepositoryImpl
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.roster.RosterBatchEntry
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterRoleChange
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 批量更新（硬替换在册）测试（PRD FR-6.8）：
 * 四类差异（新增 / 职位变更 / 移出 / 无变化）在一个事务里应用，Member 永不删除，超 50 整体回滚。
 */
@RunWith(AndroidJUnit4::class)
class RosterReplaceTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: RosterCommandRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = RosterCommandRepositoryImpl(
            database = db,
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `批量替换四类操作与计数正确`() = runBlocking {
        seedRosterMember("甲", Role.MEMBER, TestData.MARCH_2026_START, 1024)
        seedRosterMember("乙", Role.MEMBER, TestData.MARCH_2026_MID, 2048)
        val removed = seedRosterMember("丙", Role.ELDER, null, 3072)
        val membersBefore = db.rowCount("members")
        val plan = RosterReplacePlan(
            toAdd = listOf(RosterBatchEntry("丁", Role.MEMBER), RosterBatchEntry("戊", Role.LEADER)),
            roleChanges = listOf(
                RosterRoleChange(member = domainMember("乙"), from = Role.MEMBER, to = Role.CO_LEADER),
            ),
            toRemove = listOf(removed),
            unchanged = listOf(rosterMember("甲")),
        )

        val result = repository.replaceRoster(plan, NOW)

        assertEquals(2, result.addedCount)
        assertEquals(1, result.removedCount)
        assertEquals(1, result.roleChangedCount)
        assertEquals(2, result.createdMemberCount)

        val unchanged = requireNotNull(db.rosterDao().getEntry(rosterMember("甲").member.id))
        assertEquals("无变化行不得被改动", 1024, unchanged.sortOrder)
        assertEquals("member", unchanged.role)
        assertEquals(TestData.MARCH_2026_START, unchanged.joinedAt)

        val changed = requireNotNull(db.rosterDao().getEntry(rosterMember("乙").member.id))
        assertEquals("coLeader", changed.role)
        assertEquals("改职位不动入册时间/排序", TestData.MARCH_2026_MID, changed.joinedAt)
        assertEquals(2048, changed.sortOrder)

        assertEquals("移出只删在册记录", null, db.rosterDao().getEntry(removed.member.id))
        assertEquals("新增 2 个身份、不删任何 Member", membersBefore + 2, db.rowCount("members"))
        assertTrue("移出者 Member 必须保留", db.memberDao().getById(removed.member.id) != null)

        val memberD = requireNotNull(db.memberDao().findByCanonicalName("丁")).id
        val memberE = requireNotNull(db.memberDao().findByCanonicalName("戊")).id
        val newEntries = db.rosterDao().getAllOrdered().filter {
            it.memberId == memberD || it.memberId == memberE
        }
        assertEquals(listOf(3072, 4096), newEntries.map { it.sortOrder })
        assertEquals(listOf("member", "leader"), newEntries.map { it.role })
        assertEquals(listOf(NOW, NOW), newEntries.map { it.joinedAt })
    }

    @Test
    fun `批量替换不得删除任何 Member`() = runBlocking {
        seedRosterMember("甲", Role.MEMBER, NOW, 1024)
        val removed = seedRosterMember("丙", Role.ELDER, null, 2048)
        val plan = RosterReplacePlan(
            toAdd = listOf(RosterBatchEntry("丁")),
            roleChanges = emptyList(),
            toRemove = listOf(removed),
            unchanged = listOf(rosterMember("甲")),
        )
        val membersBefore = db.rowCount("members")

        repository.replaceRoster(plan, NOW)

        assertEquals("新增 1 人，删 0 人", membersBefore + 1, db.rowCount("members"))
        assertEquals(2, db.rosterDao().countAll())
    }

    @Test
    fun `批量替换新增时复用已有身份不新建`() = runBlocking {
        db.insertMember(TestData.member(canonicalName = "老人", key = "key-老人"))
        val oldId = requireNotNull(db.memberDao().findByCanonicalName("老人")).id
        val plan = RosterReplacePlan(
            toAdd = listOf(RosterBatchEntry("老人", Role.ELDER, existingMemberId = oldId)),
            roleChanges = emptyList(),
            toRemove = emptyList(),
            unchanged = emptyList(),
        )

        val result = repository.replaceRoster(plan, NOW)

        assertEquals(1, result.addedCount)
        assertEquals(0, result.createdMemberCount)
        assertEquals(1, db.rowCount("members"))
        val entry = requireNotNull(db.rosterDao().getEntry(domainMember("老人").id))
        assertEquals("elder", entry.role)
        assertEquals(NOW, entry.joinedAt)
        assertEquals(1024, entry.sortOrder)
    }

    @Test
    fun `批量替换超过五十人拒绝且库内不变`() = runBlocking {
        seedRoster(50)
        val unchanged = mutableListOf<RosterMember>()
        db.rosterDao().getAllOrdered().forEach { unchanged += rosterMemberById(it.memberId) }
        val plan = RosterReplacePlan(
            toAdd = listOf(RosterBatchEntry("超限新人")),
            roleChanges = emptyList(),
            toRemove = emptyList(),
            unchanged = unchanged,
        )

        val failure = runCatching { repository.replaceRoster(plan, NOW) }.exceptionOrNull()

        assertTrue(
            "期望 RosterLimitExceededException，实际：${failure ?: "替换成功"}",
            failure is RosterLimitExceededException,
        )
        assertEquals(50, (failure as RosterLimitExceededException).limit)
        assertEquals(50, failure.currentCount)
        assertEquals("净增 1 人 ⇒ 51 人，超过 50", 1, failure.requestedCount)
        assertEquals(50, db.rosterDao().countAll())
        assertEquals("超限不得新建身份", 50, db.rowCount("members"))
        assertEquals("超限不得改动职位", "member", db.rosterDao().getAllOrdered().first().role)
    }

    @Test
    fun `批量替换空名单不执行`() = runBlocking {
        seedRoster(2)

        val failure = runCatching {
            repository.replaceRoster(
                RosterReplacePlan(
                    toAdd = emptyList(),
                    roleChanges = emptyList(),
                    toRemove = emptyList(),
                    unchanged = emptyList(),
                ),
                NOW,
            )
        }.exceptionOrNull()

        assertTrue(
            "空名单必须拒绝执行（FR-6.8 防误清空），实际：${failure ?: "执行成功"}",
            failure is IllegalArgumentException,
        )
        assertEquals(2, db.rosterDao().countAll())
    }

    @Test
    fun `批量替换职位变更对象不在册时跳过`() = runBlocking {
        db.insertMember(TestData.member(canonicalName = "离队者", key = "key-离队者"))
        val plan = RosterReplacePlan(
            toAdd = listOf(RosterBatchEntry("新人")),
            roleChanges = listOf(
                RosterRoleChange(member = domainMember("离队者"), from = Role.MEMBER, to = Role.ELDER),
            ),
            toRemove = emptyList(),
            unchanged = emptyList(),
        )

        val result = repository.replaceRoster(plan, NOW)

        assertEquals(0, result.roleChangedCount)
        assertEquals(1, result.addedCount)
        assertEquals(1, db.rosterDao().countAll())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun domainMember(name: String): Member =
        MemberMapper.toDomain(requireNotNull(db.memberDao().findByCanonicalName(name)))

    private suspend fun rosterMember(name: String): RosterMember = rosterMemberById(domainMember(name).id)

    private suspend fun rosterMemberById(memberId: Long): RosterMember = RosterMember(
        member = MemberMapper.toDomain(requireNotNull(db.memberDao().getById(memberId))),
        entry = RosterMapper.toDomain(requireNotNull(db.rosterDao().getEntry(memberId))),
    )

    private suspend fun seedRosterMember(
        name: String,
        role: Role,
        joinedAt: Long?,
        sortOrder: Int,
    ): RosterMember {
        val memberId = db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberId,
                role = role.wireValue,
                joinedAt = joinedAt,
                sortOrder = sortOrder,
            ),
        )
        return rosterMemberById(memberId)
    }

    /** 造 n 个在册成员（sortOrder = i × 1024），用于 50 人上限测试。 */
    private suspend fun seedRoster(count: Int) {
        repeat(count) { index ->
            seedRosterMember("成员$index", Role.MEMBER, NOW, (index + 1) * 1024)
        }
    }

    private companion object {
        const val NOW: Long = 1_800_000_000_000L
    }
}
