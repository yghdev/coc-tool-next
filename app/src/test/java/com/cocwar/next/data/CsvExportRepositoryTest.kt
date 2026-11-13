package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.CsvExportRepositoryImpl
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * CSV 导出数据读取测试（PRD FR-3.6 / FR-8.4）。
 *
 * 断言到导出模型的逐字段：事件排序、成员 rank、进攻 order 与实际槽位、职位映射（在册 → 角色，
 * 离队/无在册 → 成员）、名字用当场 playerName、对手序号 null 语义；并验证只读无副作用。
 */
@RunWith(AndroidJUnit4::class)
class CsvExportRepositoryTest {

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
    fun `空库返回空列表`() = runBlocking {
        assertTrue(repository.loadAllEvents().isEmpty())
        assertNull(repository.loadEvent("missing"))
    }

    @Test
    fun `多事件按 createdAt 升序且同一时间按 id 稳定`() = runBlocking {
        insertEvent(id = "b-evt", createdAt = TestData.MARCH_2026_MID)
        insertEvent(id = "a-evt", createdAt = TestData.MARCH_2026_START)
        insertEvent(id = "c-evt", createdAt = TestData.MARCH_2026_MID)

        val events = repository.loadAllEvents()

        assertEquals(listOf("a-evt", "b-evt", "c-evt"), events.map { it.id })
    }

    @Test
    fun `成员按 rank 升序`() = runBlocking {
        insertEvent(id = "evt-1", createdAt = TestData.MARCH_2026_START)
        val memberA = insertMember("余味")
        val memberB = insertMember("余味1")
        val memberC = insertMember("余味2")
        // 写入顺序刻意打乱：rank 3 → 1 → 2；同场三个不同身份（同一身份不能一场出现两次）。
        insertWarMember("evt-1", memberA, rank = 3, playerName = "余味")
        insertWarMember("evt-1", memberB, rank = 1, playerName = "余味1")
        insertWarMember("evt-1", memberC, rank = 2, playerName = "余味2")

        val members = repository.loadAllEvents().single().members

        assertEquals(listOf(1, 2, 3), members.map { it.rank })
        assertEquals(listOf("余味1", "余味2", "余味"), members.map { it.name })
    }

    @Test
    fun `进攻按 order 升序且只包含实际存在的进攻`() = runBlocking {
        insertEvent(id = "evt-attacks", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("余味")
        val warMemberId = insertWarMember("evt-attacks", member, rank = 1, playerName = "余味")
        // 先写第二次进攻、再写第一次。
        insertAttack(warMemberId, order = 2, destruction = 60, opponentRank = 5)
        insertAttack(warMemberId, order = 1, destruction = 100, opponentRank = 1)

        val attacks = repository.loadAllEvents().single().members.single().attacks

        assertEquals(listOf(100, 60), attacks.map { it.destruction })
        assertEquals(listOf(1, 5), attacks.map { it.opponentRank })
    }

    @Test
    fun `空槽与空刀占位语义正确`() = runBlocking {
        insertEvent(id = "evt-slots", createdAt = TestData.MARCH_2026_START)
        val onlyOne = insertMember("余味")
        val empty = insertMember("余味1")
        val oneId = insertWarMember("evt-slots", onlyOne, rank = 1, playerName = "余味")
        val emptyId = insertWarMember("evt-slots", empty, rank = 2, playerName = "余味1")
        insertAttack(oneId, order = 1, destruction = 80, opponentRank = null)
        // 空刀占位：真实存在的进攻行，destruction = 0。
        insertAttack(emptyId, order = 1, destruction = 0, opponentRank = null)

        val members = repository.loadAllEvents().single().members

        assertEquals("只放实际存在的进攻（≤2）", 1, members[0].attacks.size)
        assertEquals(80, members[0].attacks.single().destruction)
        assertNull("未记录的对手序号必须保持 null", members[0].attacks.single().opponentRank)
        assertEquals(0, members[1].attacks.single().destruction)
    }

    @Test
    fun `完全没有进攻行的成员得到空列表`() = runBlocking {
        insertEvent(id = "evt-no-attack", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("余味")
        insertWarMember("evt-no-attack", member, rank = 1, playerName = "余味")

        val exported = repository.loadAllEvents().single().members.single()

        assertTrue("缺失槽位由 formatter 补，模型不造假数据", exported.attacks.isEmpty())
    }

    @Test
    fun `联赛单刀映射`() = runBlocking {
        insertEvent(
            id = "league-1",
            createdAt = TestData.MARCH_2026_MID,
            type = WarType.LEAGUE,
            round = 3,
            name = "1260303",
        )
        val member = insertMember("余味")
        val warMemberId = insertWarMember("league-1", member, rank = 1, playerName = "余味")
        insertAttack(warMemberId, order = 1, destruction = 100, opponentRank = 2)

        val event = repository.loadAllEvents().single()

        assertEquals(WarType.LEAGUE, event.type)
        assertEquals(1, event.members.single().attacks.size)
        assertEquals(100, event.members.single().attacks.single().destruction)
    }

    @Test
    fun `职位按 memberId 从当前在册记录映射`() = runBlocking {
        insertEvent(id = "evt-roles", createdAt = TestData.MARCH_2026_START)
        val leader = insertMember("首领")
        val coLeader = insertMember("副首领")
        val elder = insertMember("长老")
        insertWarMember("evt-roles", leader, rank = 1, playerName = "首领")
        insertWarMember("evt-roles", coLeader, rank = 2, playerName = "副首领")
        insertWarMember("evt-roles", elder, rank = 3, playerName = "长老")
        insertRoster(leader, Role.LEADER)
        insertRoster(coLeader, Role.CO_LEADER)
        insertRoster(elder, Role.ELDER)

        val roles = repository.loadAllEvents().single().members.map { it.role }

        assertEquals(listOf(Role.LEADER, Role.CO_LEADER, Role.ELDER), roles)
    }

    @Test
    fun `无在册记录或已离队回退为成员`() = runBlocking {
        insertEvent(id = "evt-left", createdAt = TestData.MARCH_2026_START)
        val neverInRoster = insertMember("从没入册")
        val leftMember = insertMember("离队者")
        insertWarMember("evt-left", neverInRoster, rank = 1, playerName = "从没入册")
        insertWarMember("evt-left", leftMember, rank = 2, playerName = "离队者")
        // 只有另一名成员在册（离队者没有 RosterEntry）。
        insertRoster(neverInRoster, Role.MEMBER)

        val roles = repository.loadAllEvents().single().members.map { it.role }

        assertEquals(listOf(Role.MEMBER, Role.MEMBER), roles)
    }

    @Test
    fun `名字使用当场 playerName 而不是 rawName 或 canonicalName`() = runBlocking {
        insertEvent(id = "evt-name", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("当前规范名")
        insertWarMember(
            "evt-name",
            member,
            rank = 1,
            playerName = "余味2",
            rawName = "余味",
        )

        val exported = repository.loadAllEvents().single().members.single()

        assertEquals("余味2", exported.name)
    }

    @Test
    fun `名字含逗号与引号原样返回`() = runBlocking {
        insertEvent(id = "evt-comma", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("名字含逗号")
        insertWarMember("evt-comma", member, rank = 1, playerName = "余味, \"首领\"")

        assertEquals("余味, \"首领\"", repository.loadAllEvents().single().members.single().name)
    }

    @Test
    fun `事件字段逐项映射`() = runBlocking {
        insertEvent(
            id = "evt-fields",
            createdAt = TestData.MARCH_2026_MID,
            type = WarType.WAR,
            round = 0,
            name = "0260302",
        )

        val event = repository.loadAllEvents().single()

        assertEquals("evt-fields", event.id)
        assertEquals("0260302", event.name)
        assertEquals(WarType.WAR, event.type)
        assertEquals(TestData.MARCH_2026_MID, event.createdAt)
        assertEquals(0, event.members.size)
    }

    @Test
    fun `loadEvent 与 loadAllEvents 对同一场结果一致`() = runBlocking {
        insertEvent(id = "evt-same", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("余味")
        val warMemberId = insertWarMember("evt-same", member, rank = 1, playerName = "余味", totalStars = 3)
        insertAttack(warMemberId, order = 1, destruction = 100, opponentRank = 1)
        insertRoster(member, Role.LEADER)

        val single = requireNotNull(repository.loadEvent("evt-same"))
        val fromAll = repository.loadAllEvents().single()

        assertEquals(fromAll, single)
    }

    @Test
    fun `总星数原样映射`() = runBlocking {
        insertEvent(id = "evt-stars", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("余味")
        insertWarMember("evt-stars", member, rank = 1, playerName = "余味", totalStars = 5)

        assertEquals(5, repository.loadAllEvents().single().members.single().totalStars)
    }

    @Test
    fun `读取全量与单场均不修改数据库`() = runBlocking {
        insertEvent(id = "evt-readonly", createdAt = TestData.MARCH_2026_START)
        val member = insertMember("余味")
        val warMemberId = insertWarMember("evt-readonly", member, rank = 1, playerName = "余味")
        insertAttack(warMemberId, order = 1, destruction = 100, opponentRank = 1)
        insertRoster(member, Role.ELDER)
        val countsBefore = listOf("war_events", "members", "war_members", "attacks", "roster_entries")
            .map { table -> table to db.rowCount(table) }

        repository.loadAllEvents()
        repository.loadEvent("evt-readonly")

        assertEquals(
            countsBefore,
            listOf("war_events", "members", "war_members", "attacks", "roster_entries")
                .map { table -> table to db.rowCount(table) },
        )
    }

    @Test
    fun `不存在的单场返回 null 且不影响其他事件`() = runBlocking {
        insertEvent(id = "evt-existing", createdAt = TestData.MARCH_2026_START)

        assertNull(repository.loadEvent("does-not-exist"))
        assertEquals(1, repository.loadAllEvents().size)
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private suspend fun insertEvent(
        id: String,
        createdAt: Long,
        type: WarType = WarType.WAR,
        round: Int = if (type == WarType.WAR) 0 else 1,
        name: String = if (type == WarType.WAR) "0260301" else "1260301",
    ) {
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = id,
                name = name,
                type = type.wireValue,
                round = round,
                createdAt = createdAt,
            ),
        )
    }

    private suspend fun insertMember(name: String): Long =
        db.insertMember(TestData.member(canonicalName = name, key = "key-$name"))

    private suspend fun insertWarMember(
        eventId: String,
        memberId: Long,
        rank: Int,
        playerName: String,
        rawName: String = playerName,
        totalStars: Int = 0,
    ): Long = db.warMemberDao().insert(
        TestEntities.warMember(
            eventId = eventId,
            memberId = memberId,
            rank = rank,
            rawName = rawName,
            playerName = playerName,
            totalStars = totalStars,
        ),
    )

    private suspend fun insertAttack(
        warMemberId: Long,
        order: Int,
        destruction: Int,
        opponentRank: Int? = null,
    ): Long = db.attackDao().insert(
        TestEntities.attack(
            warMemberId = warMemberId,
            attackOrder = order,
            destruction = destruction,
            opponentRank = opponentRank,
        ),
    )

    private suspend fun insertRoster(memberId: Long, role: Role) {
        db.rosterDao().insert(
            com.cocwar.next.data.local.entity.RosterEntryEntity(
                memberId = memberId,
                role = role.wireValue,
                joinedAt = TestData.MARCH_2026_START,
                sortOrder = (memberId.toInt() * 1024).coerceAtLeast(1024),
            ),
        )
    }
}
