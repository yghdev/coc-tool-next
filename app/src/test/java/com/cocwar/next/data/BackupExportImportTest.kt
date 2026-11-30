package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupLogicalHash
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import com.cocwar.next.support.FakeTraceStore

/**
 * 备份导出与「导出 → 空库 → 导入」往返测试（PRD FR-8.1 / 7.1 / 7.2 / 7.8 / RL-6 / RL-16）。
 *
 * 逐字段核对 7.8 表一的业务字段，而不是只比较行数；内部自增 id 与 importedAt 不在承诺范围。
 */
@RunWith(AndroidJUnit4::class)
class BackupExportImportTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: BackupRepositoryImpl

    @Before
    fun setUp() {
        BackupTestSupport.cleanAutoBackupDir()
        db = TestDatabase.create()
        repository = BackupTestSupport.repository(db)
    }

    @After
    fun tearDown() {
        db.close()
        BackupTestSupport.cleanAutoBackupDir()
    }

    @Test
    fun `RL-6 导出到空库再导入业务字段逐字段一致`() = runBlocking {
        seedBackupFixture(db)
        val exported = BackupTestSupport.exportContent(repository)

        val targetDb = TestDatabase.create()
        try {
            val targetRepository = BackupTestSupport.repository(targetDb)
            val result = targetRepository.importBackup(exported)

            assertEquals(2, result.insertedEvents)
            assertEquals(0, result.skippedSameEvents)
            assertEquals(0, result.adoptedConflictEvents)
            assertEquals(0, result.keptLocalConflictEvents)
            assertNull("空库导入不需要自动备份", result.autoBackupFileName)

            val reimported = BackupTestSupport.exportContent(targetRepository)
            // 三张表的行逐行相等（含行序：文件内行序按主键升序）。
            assertEquals(BackupTestSupport.stripMeta(exported).events, reimported.events)
            assertEquals(BackupTestSupport.stripMeta(exported).members, reimported.members)
            assertEquals(BackupTestSupport.stripMeta(exported).roster, reimported.roster)

            // 事件业务字段（7.8 表一）。
            val events = reimported.events.associateBy { it.eventKey }
            val war = requireNotNull(events["0260301"])
            assertEquals("0260301", war.eventName)
            assertEquals(WarType.WAR, war.type)
            assertEquals(0, war.round)
            assertEquals(5, war.clanTotalStars)
            assertEquals("已使用进攻 100/75/50 ⇒ 75.0%", "75.0%", war.clanTotalDestruction)
            assertFalse(war.isSample)
            assertEquals(TestData.MARCH_2026_START, war.createdAt)
            val league = requireNotNull(events["1260301"])
            assertEquals(WarType.LEAGUE, league.type)
            assertEquals(1, league.round)
            assertEquals(1, league.clanTotalStars)
            assertEquals("60.0%", league.clanTotalDestruction)
            assertEquals(TestData.MARCH_2026_MID, league.createdAt)

            // 成员行：rank/名字/职位/星数/关联状态/进攻（含空刀、未记录、原始星数）。
            val warRows = reimported.members.filter { it.eventKey == "0260301" }.sortedBy { it.rank }
            assertEquals(listOf(1, 2), warRows.map { it.rank })
            assertEquals(listOf("余味", "余味1"), warRows.map { it.playerName })
            assertEquals(listOf("余味", "余味1"), warRows.map { it.rawName })
            assertEquals(listOf(Role.LEADER, Role.ELDER), warRows.map { it.role })
            assertEquals(listOf(3, 2), warRows.map { it.totalStars })
            assertEquals(
                listOf(LinkStatus.CONFIRMED, LinkStatus.PENDING),
                warRows.map { it.linkStatus },
            )
            assertEquals(listOf("key-yuwei", "key-yuwei1"), warRows.map { it.memberKey })
            assertEquals(100, warRows[0].attack1!!.destruction)
            assertEquals(1, warRows[0].attack1!!.opponentRank)
            assertEquals(3, warRows[0].attack1!!.rawStars)
            assertEquals("空刀占位必须原样还原", 0, warRows[0].attack2!!.destruction)
            assertNull(warRows[0].attack2!!.opponentRank)
            assertNull(warRows[0].attack2!!.rawStars)
            assertEquals(75, warRows[1].attack1!!.destruction)
            assertEquals(2, warRows[1].attack1!!.opponentRank)
            assertEquals(2, warRows[1].attack1!!.rawStars)
            assertEquals(50, warRows[1].attack2!!.destruction)
            assertNull("未记录的对手序号必须保持 null", warRows[1].attack2!!.opponentRank)

            val leagueRow = reimported.members.single { it.eventKey == "1260301" }
            assertEquals(1, leagueRow.rank)
            assertEquals("联赛只有一刀", 60, leagueRow.attack1!!.destruction)
            assertEquals(3, leagueRow.attack1!!.opponentRank)
            assertEquals(1, leagueRow.attack1!!.rawStars)
            assertNull("联赛没有第二刀", leagueRow.attack2)

            // 花名册：memberKey/role/joinedAt/sortOrder 全保留。
            assertEquals(listOf("余味", "余味1"), reimported.roster.map { it.nickname })
            assertEquals(listOf("key-yuwei", "key-yuwei1"), reimported.roster.map { it.memberKey })
            assertEquals(listOf(Role.CO_LEADER, Role.ELDER), reimported.roster.map { it.role })
            assertEquals(TestData.MARCH_2026_START, reimported.roster[0].joinedAt)
            assertNull("joinedAt 未知必须保持 null，不猜", reimported.roster[1].joinedAt)
            assertEquals(listOf(1024, 4096), reimported.roster.map { it.sortOrder })
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `导出 meta 字段与结果统计完整`() = runBlocking {
        seedBackupFixture(db)

        val output = ByteArrayOutputStream()
        val result = repository.exportBackup(output, "9.9.9")
        val content = BackupTestSupport.readSuccess(repository, ByteArrayInputStream(output.toByteArray()))
        val meta = requireNotNull(content.meta) { "导出必须写 meta.json（PRD 7.3）" }

        assertEquals(1, meta.formatVersion)
        assertEquals("coc-war-tool", meta.app)
        assertEquals("9.9.9", meta.appVersion)
        assertEquals(BackupTestSupport.FIXED_NOW, meta.exportedAt)
        assertEquals(content.counts, meta.counts)
        assertEquals(2, meta.counts!!.events)
        assertEquals(3, meta.counts!!.members)
        assertEquals(2, meta.counts!!.roster)
        assertEquals("meta.logicalHash 必须等于按 7.7 规范算出的内容指纹", BackupLogicalHash.compute(content), meta.logicalHash)
        assertEquals(meta.logicalHash, result.logicalHash)
        assertEquals(2, result.eventCount)
        assertEquals(3, result.memberRowCount)
        assertEquals(2, result.rosterCount)
        assertEquals(BackupTestSupport.FIXED_NOW, result.exportedAt)
    }

    @Test
    fun `同内容连续导出两次 logicalHash 与内容相同`() = runBlocking {
        seedBackupFixture(db)

        val first = BackupTestSupport.exportContent(repository)
        val second = BackupTestSupport.exportContent(repository)

        assertEquals(
            requireNotNull(first.meta).logicalHash,
            requireNotNull(second.meta).logicalHash,
        )
        assertEquals(BackupTestSupport.stripMeta(first), BackupTestSupport.stripMeta(second))
    }

    @Test
    fun `空库导出四文件只有表头且导入被拒绝`() = runBlocking {
        seedBackupFixture(db)
        db.warEventDao().deleteAll()
        db.memberDao().deleteAll()

        val output = ByteArrayOutputStream()
        val result = repository.exportBackup(output, BackupTestSupport.APP_VERSION)
        val bytes = output.toByteArray()

        assertEquals("空库也允许导出（PRD 7.1）", 0, result.eventCount)
        assertEquals(0, result.memberRowCount)
        assertEquals(0, result.rosterCount)
        val entryNames = linkedSetOf<String>()
        var eventsCsv: String? = null
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entryNames += entry.name
                if (entry.name == "events.csv") {
                    eventsCsv = zip.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        assertEquals(
            setOf("events.csv", "members.csv", "roster.csv", "meta.json"),
            entryNames,
        )
        assertTrue(
            "空库 events.csv 只有表头",
            requireNotNull(eventsCsv).removePrefix("\uFEFF").trimEnd().lines().size == 1,
        )

        // 导入侧必须拒绝空 events.csv（FR-8.2「备份中未包含任何战报数据」）。
        val outcome = BackupTestSupport.readOutcome(repository, bytes)
        assertTrue("空 events 必须被拒绝", outcome is BackupParseOutcome.Failure)
        assertEquals(BackupFailureReason.EMPTY_EVENTS_CSV, (outcome as BackupParseOutcome.Failure).reason)
    }

    @Test
    fun `文件内行序按主键升序`() = runBlocking {
        // 事件主键是 TEXT id：按 id 升序写出，与插入顺序无关。
        db.insertEvent(TestData.warEvent(id = "b-event", createdAt = TestData.MARCH_2026_START))
        db.insertEvent(TestData.warEvent(id = "a-event", createdAt = TestData.MARCH_2026_START))

        val content = BackupTestSupport.exportContent(repository)

        assertEquals(listOf("a-event", "b-event"), content.events.map { it.eventKey })
    }

    @Test
    fun `RL-16 rank 非连续与 sortOrder 非连续往返一致且排序参与指纹`() = runBlocking {
        val eventRepository = com.cocwar.next.data.repository.WarEventRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),

            traceDao = db.recognitionTraceDao(),


            store = FakeTraceStore(),
        )
        val memberIds = (1..3).map { index ->
            db.insertMember(TestData.member(canonicalName = "成员$index", key = "key-成员$index"))
        }
        val event = TestData.warEvent(id = "evt-rank", createdAt = TestData.MARCH_2026_START)
        eventRepository.saveWarEvent(
            event,
            listOf(
                TestData.withAttacks(TestData.warMember(event.id, memberIds[0], rank = 1, rawName = "成员1", totalStars = 3)),
                TestData.withAttacks(TestData.warMember(event.id, memberIds[1], rank = 3, rawName = "成员2", totalStars = 2)),
                TestData.withAttacks(TestData.warMember(event.id, memberIds[2], rank = 5, rawName = "成员3", totalStars = 1)),
            ),
        )
        db.rosterDao().insert(
            com.cocwar.next.data.local.entity.RosterEntryEntity(
                memberId = memberIds[0],
                role = "member",
                joinedAt = null,
                sortOrder = 1024,
            ),
        )
        db.rosterDao().insert(
            com.cocwar.next.data.local.entity.RosterEntryEntity(
                memberId = memberIds[2],
                role = "member",
                joinedAt = null,
                sortOrder = 4096,
            ),
        )
        val content = BackupTestSupport.exportContent(repository)
        assertEquals("rank 非连续必须原样保留", listOf(1, 3, 5), content.members.map { it.rank })
        assertEquals("sortOrder 非连续必须原样保留", listOf(1024, 4096), content.roster.map { it.sortOrder })

        val targetDb = TestDatabase.create()
        try {
            val targetRepository = BackupTestSupport.repository(targetDb)
            targetRepository.importBackup(content)
            val roundTrip = BackupTestSupport.exportContent(targetRepository)
            assertEquals(listOf(1, 3, 5), roundTrip.members.map { it.rank })
            assertEquals(listOf(1024, 4096), roundTrip.roster.map { it.sortOrder })
        } finally {
            targetDb.close()
        }

        // PRD 7.7：只改排序（不改内容）必须改变指纹。
        val reordered = content.copy(
            roster = content.roster.mapIndexed { index, row ->
                row.copy(sortOrder = if (index == 0) 2048 else 1024)
            },
        )
        assertNotEquals(
            BackupLogicalHash.compute(content),
            BackupLogicalHash.compute(reordered),
        )
    }

    @Test
    fun `导出 CSV 不含 source_batch_id`() = runBlocking {
        // 批次列是本地 1:1 关系（阶段3B），不进备份；PRD 7.2 的 8 列冻结列序不变。
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "evt-batch",
                createdAt = TestData.MARCH_2026_START,
                sourceBatchId = "batch-1",
            ),
        )

        val output = ByteArrayOutputStream()
        repository.exportBackup(output, BackupTestSupport.APP_VERSION)

        var eventsCsv: String? = null
        ZipInputStream(ByteArrayInputStream(output.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "events.csv") {
                    eventsCsv = zip.readBytes().toString(Charsets.UTF_8)
                }
            }
        }
        val text = requireNotNull(eventsCsv).removePrefix("﻿").trimEnd()
        assertFalse("备份 events.csv 不得出现批次列：$text", text.contains("source_batch_id"))
        assertFalse("批次值也不能泄漏到备份里", text.contains("batch-1"))
        assertEquals("PRD 7.2 冻结列序仍是 8 列", 8, text.lines().first().split(",").size)
    }
}