package com.cocwar.next.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.data.TestData
import com.cocwar.next.data.TestDatabase
import com.cocwar.next.data.insertAttack
import com.cocwar.next.data.insertEvent
import com.cocwar.next.data.insertMember
import com.cocwar.next.data.insertWarMember
import com.cocwar.next.data.objectNames
import com.cocwar.next.data.objectSql
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 建库与 schema 落库测试（PRD 8.3：DAO 层用真数据库测）。
 *
 * 断言的是真实 `sqlite_master`：六张业务表、唯一/普通索引、外键级联策略、
 * 以及 [DatabaseConstraints] 注册的全部触发器，而不是「编译通过」。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseSchemaTest {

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
    fun `七张表真实存在`() {
        val tables = db.objectNames("table")
        val expected = setOf(
            "war_events",
            "members",
            "war_members",
            "attacks",
            "roster_entries",
            "member_operations",
            "screenshot_batches",
        )
        assertTrue("缺少业务表：${expected - tables}", tables.containsAll(expected))
    }

    @Test
    fun `数据库版本与常量一致`() {
        assertEquals(WarToolDatabase.VERSION, db.openHelper.readableDatabase.version)
    }

    @Test
    fun `全部取值域触发器已创建`() {
        val expectedTriggers = DatabaseConstraints.ALL_TRIGGER_STATEMENTS.map { statement ->
            requireNotNull(TRIGGER_NAME_PATTERN.find(statement)) {
                "无法解析触发器名：$statement"
            }.groupValues[1]
        }.toSet()
        assertEquals(
            "触发器语句不应重名",
            DatabaseConstraints.ALL_TRIGGER_STATEMENTS.size,
            expectedTriggers.size,
        )
        assertEquals("库内触发器应与约束注册表一致", expectedTriggers, db.objectNames("trigger"))
    }

    @Test
    fun `唯一索引按 PRD 4_2_6 落库`() {
        val uniqueIndices = setOf(
            "index_war_events_external_key",
            "index_war_events_source_batch_id",
            "index_members_key",
            "index_war_members_event_id_rank",
            "index_war_members_event_id_member_id",
            "index_attacks_war_member_id_attack_order",
            "index_roster_entries_sort_order",
        )
        uniqueIndices.forEach { name ->
            val sql = db.objectSql("index", name)
            assertTrue("缺少唯一索引 $name", sql != null)
            assertTrue("索引 $name 必须是 UNIQUE：$sql", sql!!.contains("UNIQUE INDEX"))
        }
    }

    @Test
    fun `成员名与同场展示名允许重复`() {
        val memberNameSql = db.objectSql("index", "index_members_canonical_name")
        assertTrue("成员名索引应存在：$memberNameSql", memberNameSql != null)
        assertTrue("成员名索引不应 UNIQUE：$memberNameSql", !memberNameSql!!.contains("UNIQUE INDEX"))
        assertTrue(
            "同场 playerName 唯一索引应已删除",
            db.objectSql("index", "index_war_members_event_id_player_name") == null,
        )
    }

    @Test
    fun `外键级联策略按 PRD 4_2_6 落库`() {
        val warMembersSql = db.objectSql("table", "war_members")!!
        assertTrue("war_members.event_id 应级联删除", warMembersSql.contains("ON DELETE CASCADE"))
        assertTrue("war_members.member_id 应 RESTRICT", warMembersSql.contains("ON DELETE RESTRICT"))
        assertTrue(
            "attacks.war_member_id 应级联删除",
            db.objectSql("table", "attacks")!!.contains("ON DELETE CASCADE"),
        )
        assertTrue(
            "roster_entries.member_id 应级联删除",
            db.objectSql("table", "roster_entries")!!.contains("ON DELETE CASCADE"),
        )
    }

    @Test
    fun `操作记录表索引与无外键约束按 PRD 落库`() {
        val indexSql = db.objectSql("index", "index_member_operations_created_at")
        assertNotNull("created_at 索引必须存在（FR-6.10 历史倒序读取）", indexSql)
        assertTrue("created_at 索引不能是唯一索引：$indexSql", !indexSql!!.contains("UNIQUE"))
        val tableSql = db.objectSql("table", "member_operations")!!
        assertTrue(
            "member_operations 不建外键（合并删 source 后历史仍保留）：$tableSql",
            !tableSql.contains("FOREIGN KEY"),
        )
    }

    @Test
    fun `实体逐字段往返且枚举按 wire value 落库`() = runBlocking {
        val memberId = db.insertMember(
            TestData.member(canonicalName = "余味", key = "uuid-余味"),
        )
        assertTrue("自增主键必须回填", memberId > 0L)
        val member = db.memberDao().getById(memberId)!!
        assertEquals("uuid-余味", member.key)
        assertEquals("余味", member.canonicalName)
        assertEquals(TestData.MARCH_2026_START, member.createdAt)

        val event = TestData.warEvent(
            id = "evt-league-1",
            createdAt = TestData.MARCH_2026_MID,
            type = WarType.LEAGUE,
            round = 3,
            name = "1260303",
            isSample = true,
        )
        db.insertEvent(event)
        val eventEntity = db.warEventDao().getById(event.id)!!
        assertEquals("evt-league-1", eventEntity.id)
        assertEquals("evt-league-1", eventEntity.externalKey)
        assertEquals("1260303", eventEntity.name)
        assertEquals("league", eventEntity.type)
        assertEquals(3, eventEntity.round)
        assertEquals(0, eventEntity.clanTotalStars)
        assertEquals("0%", eventEntity.clanTotalDestruction)
        assertTrue(eventEntity.isSample)
        assertEquals(TestData.MARCH_2026_MID, eventEntity.createdAt)
        assertEquals(TestData.MARCH_2026_MID, eventEntity.importedAt)

        val warMemberId = db.insertWarMember(
            TestData.warMember(
                eventId = event.id,
                memberId = memberId,
                rank = 7,
                rawName = "余味",
                playerName = "余味2",
                role = Role.ELDER,
                totalStars = 5,
                linkStatus = LinkStatus.PENDING,
            ),
        )
        assertTrue("参战记录自增主键必须回填", warMemberId > 0L)
        val warMember = db.warMemberDao().getByEvent(event.id).single()
        assertEquals(warMemberId, warMember.id)
        assertEquals(event.id, warMember.eventId)
        assertEquals(memberId, warMember.memberId)
        assertEquals("余味", warMember.rawName)
        assertEquals("余味2", warMember.playerName)
        assertEquals(7, warMember.rank)
        assertEquals("elder", warMember.roleSnapshot)
        assertEquals(5, warMember.totalStars)
        assertEquals("pending", warMember.linkStatus)

        val attackId = db.insertAttack(
            TestData.attack(order = 1, destruction = 87, opponentRank = 4, rawStars = 2, warMemberId = warMemberId),
        )
        assertTrue("进攻自增主键必须回填", attackId > 0L)
        val attack = db.attackDao().getByWarMember(warMemberId).single()
        assertEquals(attackId, attack.id)
        assertEquals(warMemberId, attack.warMemberId)
        assertEquals(1, attack.attackOrder)
        assertEquals(87, attack.destruction)
        assertEquals(4, attack.opponentRank)
        assertEquals(2, attack.rawStars)
    }

    @Test
    fun `外键声明由 SQLite 强制执行`() {
        val foreignKeysEnabled = db.openHelper.readableDatabase
            .query("PRAGMA foreign_keys")
            .use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            }
        assertEquals("外键约束必须开启（PRD 4.2.6 RESTRICT/CASCADE 依赖它）", 1, foreignKeysEnabled)
    }

    private companion object {
        private val TRIGGER_NAME_PATTERN =
            Regex("""CREATE TRIGGER IF NOT EXISTS (\w+)""")
    }
}