package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.WarImportRepositoryImpl
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.LeagueMonthFullException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 导入保存主路径测试（PRD FR-1.6 / 4.3 / 4.3.1 / 4.6.3 / 6.9 / RL-1 / RL-15）。
 *
 * 断言一律打到真实 SQLite：事件 / 参战 / 进攻 / 身份 / 在册五张表逐字段核对，
 * 而不是只断言「保存没抛异常」。
 */
@RunWith(AndroidJUnit4::class)
class WarImportRepositoryTest {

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
    fun `RL-1 五十人部落战导入逐字段落库`() = runBlocking {
        val before = System.currentTimeMillis()
        val rows = (1..50).map { rank ->
            ImportTestData.row(
                rank = rank,
                rawName = "成员%02d".format(rank),
                role = when (rank) {
                    1 -> Role.LEADER
                    2 -> Role.CO_LEADER
                    3 -> Role.ELDER
                    else -> Role.MEMBER
                },
                totalStars = rank % 4,
                linkStatus = if (rank % 5 == 0) LinkStatus.PENDING else LinkStatus.CONFIRMED,
                attacks = listOf(
                    ImportTestData.attack(order = 1, destruction = (rank * 2) % 101, opponentRank = rank, rawStars = rank % 4),
                    ImportTestData.attack(order = 2, destruction = if (rank % 3 == 0) 0 else 50, rawStars = 0),
                ),
            )
        }

        val result = repository.commitImport(ImportTestData.request(rows = rows))

        assertEquals(50, result.newMemberCount)
        assertEquals("0260301", result.eventName)

        val event = db.warEventDao().getById(result.eventId)!!
        assertEquals("0260301", event.name)
        assertEquals("war", event.type)
        assertEquals(0, event.round)
        assertEquals("externalKey 创建时 = 自身 id（PRD 4.2.1）", result.eventId, event.externalKey)
        // Σ(rank % 4, rank 1..50) = 12 × (0+1+2+3) + 1 + 2 = 75。
        assertEquals(75, event.clanTotalStars)
        // 已使用进攻 = 50 把 (2..100) + 34 把 50% ⇒ 均值 50.595… ⇒ "50.6%"。
        assertEquals("50.6%", event.clanTotalDestruction)
        assertEquals(TestData.MARCH_2026_START, event.createdAt)
        assertTrue("importedAt 是本机录入时刻", event.importedAt in before..System.currentTimeMillis())
        assertFalse(event.isSample)

        val members = db.warMemberDao().getByEvent(result.eventId)
        assertEquals(50, members.size)
        assertEquals((1..50).toList(), members.map { it.rank })
        assertEquals((1..50).map { "成员%02d".format(it) }, members.map { it.rawName })
        assertEquals("正常情况 playerName 等于 rawName", members.map { it.rawName }, members.map { it.playerName })
        assertEquals(
            listOf("leader", "coLeader", "elder") + List(47) { "member" },
            members.map { it.roleSnapshot },
        )
        assertEquals((1..50).map { it % 4 }, members.map { it.totalStars })
        assertEquals(
            (1..50).map { if (it % 5 == 0) "pending" else "confirmed" },
            members.map { it.linkStatus },
        )
        assertTrue(members.all { it.id > 0L && it.eventId == result.eventId })

        members.forEachIndexed { index, member ->
            val rank = index + 1
            val identity = db.memberDao().getById(member.memberId)!!
            assertEquals("成员%02d".format(rank), identity.canonicalName)
            val attacks = db.attackDao().getByWarMember(member.id)
            assertEquals(listOf(1, 2), attacks.map { it.attackOrder })
            assertEquals(
                listOf((rank * 2) % 101, if (rank % 3 == 0) 0 else 50),
                attacks.map { it.destruction },
            )
            assertEquals(listOf<Int?>(rank, null), attacks.map { it.opponentRank })
            assertEquals(listOf<Int?>(rank % 4, 0), attacks.map { it.rawStars })
            assertTrue("进攻必须引用刚插入的参战记录 id", attacks.all { it.warMemberId == member.id })
        }

        val roster = db.rosterDao().observeAll().first()
        assertEquals("50 名新成员全部入册", 50, roster.size)
        assertEquals("间隔 1024 连续分配", (1..50).map { it * 1024 }, roster.map { it.entry.sortOrder })
        roster.forEach { row ->
            val identity = db.memberDao().getById(row.entry.memberId)!!
            assertEquals("入册时间 = 导入时刻", identity.createdAt, row.entry.joinedAt)
        }
        assertEquals(50, db.rowCount("members"))
        assertEquals(50, db.rowCount("roster_entries"))
        assertEquals(100, db.rowCount("attacks"))
    }

    @Test
    fun `新成员导入同时写入在册记录`() = runBlocking {
        val before = System.currentTimeMillis()
        val rows = listOf(
            ImportTestData.row(rank = 1, rawName = "余味", role = Role.LEADER, totalStars = 3),
            ImportTestData.row(rank = 2, rawName = "余味1", role = Role.ELDER, totalStars = 1),
        )

        val result = repository.commitImport(ImportTestData.request(rows = rows))

        assertEquals(2, result.newMemberCount)
        val roster = db.rosterDao().observeAll().first()
        assertEquals(listOf(1024, 2048), roster.map { it.entry.sortOrder })
        assertEquals(listOf("leader", "elder"), roster.map { it.entry.role })
        assertEquals(listOf("余味", "余味1"), roster.map { it.member.canonicalName })
        roster.forEach { row ->
            assertTrue("joinedAt 必须是 now 量级", row.entry.joinedAt!! >= before)
            assertEquals(row.member.createdAt, row.entry.joinedAt)
        }
    }

    @Test
    fun `已在册成员导入不覆盖职位入册时间与顺序`() = runBlocking {
        val oldMemberId = db.insertMember(TestData.member(canonicalName = "老成员"))
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = oldMemberId,
                role = Role.LEADER.wireValue,
                joinedAt = TestData.MARCH_2026_MID,
                sortOrder = 1024,
            ),
        )
        val rows = listOf(
            ImportTestData.row(
                rank = 1,
                rawName = "老成员",
                role = Role.MEMBER,
                identity = com.cocwar.next.domain.imports.ImportIdentityChoice.Existing(oldMemberId),
            ),
            ImportTestData.row(rank = 2, rawName = "新人", role = Role.ELDER),
        )

        repository.commitImport(ImportTestData.request(rows = rows))

        val oldEntry = db.rosterDao().getEntry(oldMemberId)!!
        assertEquals("已离队/在册状态不被导入覆盖", Role.LEADER.wireValue, oldEntry.role)
        assertEquals(TestData.MARCH_2026_MID, oldEntry.joinedAt)
        assertEquals(1024, oldEntry.sortOrder)
        val roster = db.rosterDao().observeAll().first()
        assertEquals(listOf(1024, 2048), roster.map { it.entry.sortOrder })
        val members = db.warMemberDao().getByEvent(db.warEventDao().getInRange(0, Long.MAX_VALUE).single().id)
        assertEquals("角色快照按本场导入值", listOf("member", "elder"), members.map { it.roleSnapshot })
    }

    @Test
    fun `在册顺序从现有最大值继续递增`() = runBlocking {
        val oldMemberId = db.insertMember(TestData.member(canonicalName = "老成员"))
        db.rosterDao().insert(
            RosterEntryEntity(memberId = oldMemberId, role = "member", joinedAt = 1L, sortOrder = 5120),
        )
        val rows = listOf(
            ImportTestData.row(rank = 1, rawName = "新人甲"),
            ImportTestData.row(rank = 2, rawName = "新人乙"),
        )

        repository.commitImport(ImportTestData.request(rows = rows))

        val roster = db.rosterDao().observeAll().first()
        assertEquals(listOf(5120, 6144, 7168), roster.map { it.entry.sortOrder })
    }

    @Test
    fun `联赛当月已满七场拒绝第八场且库内条数不变`() = runBlocking {
        (1..7).forEach { round ->
            db.insertEvent(
                TestData.warEvent(
                    id = "league-$round",
                    type = WarType.LEAGUE,
                    round = round,
                    name = "12603%02d".format(round),
                ),
            )
        }
        assertEquals(7, repository.countLeagueEventsInMonth(TestData.MARCH_2026_START))

        val failure = runCatching {
            repository.commitImport(
                ImportTestData.request(
                    type = WarType.LEAGUE,
                    rows = listOf(ImportTestData.row(rank = 1, rawName = "余味")),
                ),
            )
        }.exceptionOrNull()

        assertTrue("期望联赛已满，实际：${failure ?: "保存成功"}", failure is LeagueMonthFullException)
        assertEquals(2026, (failure as LeagueMonthFullException).year)
        assertEquals(3, failure.month)
        assertEquals(7, db.rowCount("war_events"))
        assertEquals("新成员不得残留", 0, db.rowCount("members"))
        assertEquals("在册记录不得残留", 0, db.rowCount("roster_entries"))
        assertEquals(0, db.rowCount("war_members"))
        assertEquals(0, db.rowCount("attacks"))
    }

    @Test
    fun `自动取名部落战取当月最大序号加一`() = runBlocking {
        db.insertEvent(TestData.warEvent(id = "war-1", name = "0260301"))
        db.insertEvent(TestData.warEvent(id = "war-2", name = "0260302"))
        db.insertEvent(TestData.warEvent(id = "league-x", type = WarType.LEAGUE, round = 1, name = "1260305"))

        val result = repository.commitImport(
            ImportTestData.request(rows = listOf(ImportTestData.row(rank = 1, rawName = "余味"))),
        )

        assertEquals("0260303", result.eventName)
        val event = db.warEventDao().getById(result.eventId)!!
        assertEquals("0260303", event.name)
        assertEquals(0, event.round)
    }

    @Test
    fun `联赛自动取当月最小未用场次`() = runBlocking {
        db.insertEvent(TestData.warEvent(id = "l1", type = WarType.LEAGUE, round = 1, name = "1260301"))
        db.insertEvent(TestData.warEvent(id = "l3", type = WarType.LEAGUE, round = 3, name = "1260303"))

        val result = repository.commitImport(
            ImportTestData.request(
                type = WarType.LEAGUE,
                rows = listOf(
                    ImportTestData.row(
                        rank = 1,
                        rawName = "余味",
                        attacks = listOf(ImportTestData.attack(order = 1, destruction = 100, opponentRank = 1)),
                    ),
                ),
            ),
        )

        assertEquals("1260302", result.eventName)
        val event = db.warEventDao().getById(result.eventId)!!
        assertEquals("league", event.type)
        assertEquals(2, event.round)
    }

    @Test
    fun `自定义战报名原样保存且类型场次按导入类型`() = runBlocking {
        val warResult = repository.commitImport(
            ImportTestData.request(
                rows = listOf(ImportTestData.row(rank = 1, rawName = "余味")),
                name = "三月友谊赛",
            ),
        )
        val warEvent = db.warEventDao().getById(warResult.eventId)!!
        assertEquals("三月友谊赛", warEvent.name)
        assertEquals("war", warEvent.type)
        assertEquals(0, warEvent.round)

        val leagueResult = repository.commitImport(
            ImportTestData.request(
                type = WarType.LEAGUE,
                rows = listOf(ImportTestData.row(rank = 1, rawName = "余味1")),
                name = "三月联赛",
            ),
        )
        val leagueEvent = db.warEventDao().getById(leagueResult.eventId)!!
        assertEquals("三月联赛", leagueEvent.name)
        assertEquals("league", leagueEvent.type)
        assertEquals("自定义名不改变自动场次", 1, leagueEvent.round)
    }

    @Test
    fun `countLeagueEventsInMonth 只数东八区同月联赛`() = runBlocking {
        (1..2).forEach { round ->
            repository.commitImport(
                ImportTestData.request(
                    type = WarType.LEAGUE,
                    rows = listOf(ImportTestData.row(rank = 1, rawName = "联赛成员$round")),
                ),
            )
        }
        repository.commitImport(
            ImportTestData.request(rows = listOf(ImportTestData.row(rank = 1, rawName = "部落战成员"))),
        )

        assertEquals(2, repository.countLeagueEventsInMonth(TestData.MARCH_2026_START))
        assertEquals(2, repository.countLeagueEventsInMonth(TestData.MARCH_2026_END - 1))
        assertEquals(0, repository.countLeagueEventsInMonth(TestData.APRIL_2026_START))
        assertEquals(0, repository.countLeagueEventsInMonth(TestData.FEBRUARY_2026_START))
    }

    @Test
    fun `RL-14 导入的星数取游戏显示值而不是逐刀原始星数之和`() = runBlocking {
        val rows = listOf(
            ImportTestData.row(
                rank = 1,
                rawName = "补刀成员",
                totalStars = 3,
                attacks = listOf(
                    ImportTestData.attack(order = 1, destruction = 100, opponentRank = 1, rawStars = 2),
                    ImportTestData.attack(order = 2, destruction = 100, opponentRank = 1, rawStars = 2),
                ),
            ),
        )

        val result = repository.commitImport(ImportTestData.request(rows = rows))

        val event = db.warEventDao().getById(result.eventId)!!
        val member = db.warMemberDao().getByEvent(result.eventId).single()
        val attacks = db.attackDao().getByWarMember(member.id)
        assertEquals("成员总星数 = 游戏显示的有效贡献", 3, member.totalStars)
        assertEquals(3, event.clanTotalStars)
        assertEquals(4, attacks.sumOf { it.rawStars ?: 0 })
        assertNotEquals("Σ rawStars 绝不能被当成总星数（PRD 4.7 / RL-14）", 4, event.clanTotalStars)
    }

    @Test
    fun `导入结果返回事件名与新建成员数`() = runBlocking {
        val result = repository.commitImport(
            ImportTestData.request(
                rows = listOf(
                    ImportTestData.row(rank = 1, rawName = "甲"),
                    ImportTestData.row(rank = 2, rawName = "乙"),
                ),
            ),
        )

        assertEquals("0260301", result.eventName)
        assertEquals(2, result.newMemberCount)
        assertTrue(result.eventId.isNotBlank())
    }
}
