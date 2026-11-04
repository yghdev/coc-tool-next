package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.RosterCommandRepositoryImpl
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterAddTarget
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 花名册写路径测试（PRD FR-6.2 加人 / FR-6.3 改职位 / FR-6.4 移出与撤销）。
 *
 * 所有断言都打到真实 SQLite：事务回滚、50 人上限、sortOrder 间隔与撤销原排序都必须可验证。
 */
@RunWith(AndroidJUnit4::class)
class RosterCommandRepositoryTest {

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
    fun `加人复用已有身份且不新建 Member`() = runBlocking {
        val memberId = insertMember("余味")

        val result = repository.addMembers(
            RosterAddPlan(targets = listOf(RosterAddTarget(name = "余味", existingMemberId = memberId))),
            now = NOW,
        )

        assertEquals(1, result.addedCount)
        assertEquals(0, result.createdMemberCount)
        assertEquals(1, db.rowCount("members"))
        val entry = requireNotNull(db.rosterDao().getEntry(memberId))
        assertEquals("member", entry.role)
        assertEquals(NOW, entry.joinedAt)
        assertEquals(1024, entry.sortOrder)
    }

    @Test
    fun `加人新建身份且按间隔 1024 递增排序`() = runBlocking {
        val result = repository.addMembers(
            RosterAddPlan(targets = listOf(RosterAddTarget("甲"), RosterAddTarget("乙"))),
            now = NOW,
        )

        assertEquals(2, result.addedCount)
        assertEquals(2, result.createdMemberCount)
        val members = db.memberDao().getAllOrdered()
        assertEquals(listOf("甲", "乙"), members.map { it.canonicalName })
        assertTrue("新身份 key 必须是 UUID 且有值", members.all { it.key.isNotBlank() })
        assertNotEquals(members[0].key, members[1].key)
        assertEquals(listOf(NOW, NOW), members.map { it.createdAt })
        val entries = db.rosterDao().getAllOrdered()
        assertEquals(listOf(1024, 2048), entries.map { it.sortOrder })
        assertEquals(listOf("member", "member"), entries.map { it.role })
        assertEquals(listOf(NOW, NOW), entries.map { it.joinedAt })
    }

    @Test
    fun `加人时已在册的目标被跳过`() = runBlocking {
        val memberId = insertMember("余味")
        insertEntry(memberId, role = Role.LEADER, joinedAt = TestData.MARCH_2026_START, sortOrder = 3072)

        val result = repository.addMembers(
            RosterAddPlan(targets = listOf(RosterAddTarget(name = "余味", existingMemberId = memberId))),
            now = NOW,
        )

        assertEquals(0, result.addedCount)
        assertEquals(0, result.createdMemberCount)
        val entry = requireNotNull(db.rosterDao().getEntry(memberId))
        assertEquals("leader", entry.role)
        assertEquals(TestData.MARCH_2026_START, entry.joinedAt)
        assertEquals(3072, entry.sortOrder)
    }

    @Test
    fun `加人净增到五十人边界成功`() = runBlocking {
        seedRoster(49)

        val result = repository.addMembers(
            RosterAddPlan(targets = listOf(RosterAddTarget("第五十人"))),
            now = NOW,
        )

        assertEquals(1, result.addedCount)
        assertEquals(1, result.createdMemberCount)
        assertEquals(50, db.rosterDao().countAll())
        assertEquals("第 50 人 sortOrder = 50 × 1024", 50 * 1024, db.rosterDao().maxSortOrder())
    }

    @Test
    fun `加人超过五十人拒绝且无任何写入`() = runBlocking {
        seedRoster(50)

        val failure = runCatching {
            repository.addMembers(
                RosterAddPlan(targets = listOf(RosterAddTarget("超限者"))),
                now = NOW,
            )
        }.exceptionOrNull()

        assertTrue("期望 RosterLimitExceededException，实际：${failure ?: "加人成功"}", failure is RosterLimitExceededException)
        val limit = failure as RosterLimitExceededException
        assertEquals(50, limit.limit)
        assertEquals(50, limit.currentCount)
        assertEquals(1, limit.requestedCount)
        assertEquals(50, db.rosterDao().countAll())
        assertEquals("超限不得新建身份", 50, db.rowCount("members"))
    }

    @Test
    fun `加人复用身份不存在抛错且无写入`() = runBlocking {
        val failure = runCatching {
            repository.addMembers(
                RosterAddPlan(targets = listOf(RosterAddTarget("余味", existingMemberId = 999_000L))),
                now = NOW,
            )
        }.exceptionOrNull()

        assertTrue("期望 NoSuchElementException，实际：${failure ?: "加人成功"}", failure is NoSuchElementException)
        assertEquals(0, db.rosterDao().countAll())
    }

    @Test
    fun `加人部分成功前失败时整体回滚`() = runBlocking {
        val failure = runCatching {
            repository.addMembers(
                RosterAddPlan(
                    targets = listOf(
                        RosterAddTarget("先新建的人"),
                        RosterAddTarget("幽灵", existingMemberId = 999_000L),
                    ),
                ),
                now = NOW,
            )
        }.exceptionOrNull()

        assertNotNull("第二次解析必须失败", failure)
        assertEquals("失败不得留下先新建的 Member", 0, db.rowCount("members"))
        assertEquals("失败不得留下半份在册记录", 0, db.rosterDao().countAll())
    }

    @Test
    fun `改职位只改 role 不动入册时间与排序`() = runBlocking {
        val first = insertMember("余味")
        val second = insertMember("余味1")
        insertEntry(first, role = Role.LEADER, joinedAt = TestData.MARCH_2026_START, sortOrder = 1024)
        insertEntry(second, role = Role.MEMBER, joinedAt = null, sortOrder = 2048)

        repository.updateRole(second, Role.ELDER)

        val updated = requireNotNull(db.rosterDao().getEntry(second))
        assertEquals("elder", updated.role)
        assertEquals(null, updated.joinedAt)
        assertEquals(2048, updated.sortOrder)
        assertEquals("其他在册记录不受影响", "leader", db.rosterDao().getEntry(first)!!.role)
    }

    @Test
    fun `改职位不在花名册抛错且无写入`() = runBlocking {
        val memberId = insertMember("离队的人")

        val failure = runCatching { repository.updateRole(memberId, Role.ELDER) }.exceptionOrNull()

        assertTrue("期望 NoSuchElementException，实际：${failure ?: "改职位成功"}", failure is NoSuchElementException)
        assertEquals(null, db.rosterDao().getEntry(memberId))
    }

    @Test
    fun `移出返回完整快照且保留 Member`() = runBlocking {
        val memberId = insertMember("余味")
        insertEntry(memberId, role = Role.CO_LEADER, joinedAt = TestData.MARCH_2026_MID, sortOrder = 3072)

        val snapshot = repository.removeMember(memberId)

        assertEquals(memberId, snapshot.memberId)
        assertEquals("余味", snapshot.memberName)
        assertEquals(Role.CO_LEADER, snapshot.role)
        assertEquals(TestData.MARCH_2026_MID, snapshot.joinedAt)
        assertEquals(3072, snapshot.sortOrder)
        assertEquals("移出只删在册记录", 0, db.rosterDao().countAll())
        assertEquals("Member 必须保留（PRD 4.8）", 1, db.rowCount("members"))
    }

    @Test
    fun `移出不在花名册抛错`() = runBlocking {
        val memberId = insertMember("离队的人")

        val failure = runCatching { repository.removeMember(memberId) }.exceptionOrNull()

        assertTrue("期望 NoSuchElementException，实际：${failure ?: "移出成功"}", failure is NoSuchElementException)
        assertEquals(0, db.rosterDao().countAll())
    }

    @Test
    fun `撤销移出还原原排序与全部字段`() = runBlocking {
        val memberId = insertMember("余味")
        insertEntry(memberId, role = Role.ELDER, joinedAt = TestData.MARCH_2026_START, sortOrder = 3072)
        val snapshot = repository.removeMember(memberId)

        val restored = repository.restoreMember(snapshot)

        assertFalse("原排序空闲时必须原样还原", restored.sortOrderAdjusted)
        assertEquals(memberId, restored.entry.memberId)
        assertEquals(Role.ELDER, restored.entry.role)
        assertEquals(TestData.MARCH_2026_START, restored.entry.joinedAt)
        assertEquals(3072, restored.entry.sortOrder)
        val entry = requireNotNull(db.rosterDao().getEntry(memberId))
        assertEquals("elder", entry.role)
        assertEquals(3072, entry.sortOrder)
    }

    @Test
    fun `撤销时原排序被占用插到最近可用位置`() = runBlocking {
        val removedMemberId = insertMember("余味")
        insertEntry(removedMemberId, role = Role.CO_LEADER, joinedAt = TestData.MARCH_2026_START, sortOrder = 2048)
        val snapshot = repository.removeMember(removedMemberId)
        // 原位置被另一人占用（极端情况，PRD FR-6.4）。
        val occupier = insertMember("占位者")
        insertEntry(occupier, role = Role.MEMBER, joinedAt = NOW, sortOrder = 2048)

        val restored = repository.restoreMember(snapshot)

        assertTrue("原排序被占用必须标记 sortOrderAdjusted", restored.sortOrderAdjusted)
        assertEquals("最近可用位置 = 原位置向后找第一个空位", 2049, restored.entry.sortOrder)
        assertEquals(Role.CO_LEADER, restored.entry.role)
        assertEquals(TestData.MARCH_2026_START, restored.entry.joinedAt)
        assertEquals(2048, db.rosterDao().getEntry(occupier)!!.sortOrder)
    }

    @Test
    fun `撤销时向后连续占用则继续向后找空位`() = runBlocking {
        val removedMemberId = insertMember("余味")
        insertEntry(removedMemberId, role = Role.MEMBER, joinedAt = null, sortOrder = 2048)
        val snapshot = repository.removeMember(removedMemberId)
        listOf(2048, 2049, 2050).forEachIndexed { index, sortOrder ->
            val occupier = insertMember("占位者$index")
            insertEntry(occupier, role = Role.MEMBER, joinedAt = NOW, sortOrder = sortOrder)
        }

        val restored = repository.restoreMember(snapshot)

        assertTrue(restored.sortOrderAdjusted)
        assertEquals(2051, restored.entry.sortOrder)
    }

    @Test
    fun `撤销时成员身份不存在抛错`() = runBlocking {
        val snapshot = com.cocwar.next.domain.roster.RosterRemovedSnapshot(
            memberId = 999_000L,
            memberName = "幽灵",
            role = Role.MEMBER,
            joinedAt = null,
            sortOrder = 1024,
        )

        val failure = runCatching { repository.restoreMember(snapshot) }.exceptionOrNull()

        assertTrue("期望 NoSuchElementException，实际：${failure ?: "撤销成功"}", failure is NoSuchElementException)
        assertEquals(0, db.rosterDao().countAll())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertEntry(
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

    /** 造 n 个在册成员（sortOrder = i × 1024），用于 50 人上限边界测试。 */
    private suspend fun seedRoster(count: Int) {
        repeat(count) { index ->
            val memberId = insertMember("成员$index")
            insertEntry(memberId, role = Role.MEMBER, joinedAt = NOW, sortOrder = (index + 1) * 1024)
        }
    }

    private companion object {
        const val NOW: Long = 1_800_000_000_000L
    }
}
