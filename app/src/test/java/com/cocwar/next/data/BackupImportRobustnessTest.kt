package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.backup.BackupAttackRow
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupCsvCodec
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupMetaCodec
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.model.LinkStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 备份导入的防御与兜底测试（PRD 7.1 / 7.2 / 7.6 / 11.4 场景 4–6）。
 *
 * 重点：缺 meta / 缺 members.csv 仍可导入；缺 events.csv / 损坏 CSV 整体拒绝且**不改本地数据**；
 * 旧备份无成员ID时按名称匹配；新成员同名按 PRD 4.6.1 追加后缀。
 */
@RunWith(AndroidJUnit4::class)
class BackupImportRobustnessTest {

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
    fun `缺失 meta_json 仍可导入`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)
        // 手工重打包：恰好三张 CSV，没有 meta.json。
        val zip = BackupTestSupport.zipEntries(
            listOf(
                "events.csv" to BackupCsvCodec.encodeEvents(content.events),
                "members.csv" to BackupCsvCodec.encodeMembers(content.members),
                "roster.csv" to BackupCsvCodec.encodeRoster(content.roster),
            ),
        )

        val parsed = BackupTestSupport.readOutcome(repository, zip)

        assertTrue("缺 meta 不得拒绝导入", parsed is BackupParseOutcome.Success)
        val noMeta = (parsed as BackupParseOutcome.Success).content
        assertNull("meta 缺失时 meta = null", noMeta.meta)
        val targetDb = TestDatabase.create()
        try {
            val result = BackupTestSupport.repository(targetDb).importBackup(noMeta)
            assertEquals(2, result.insertedEvents)
            assertEquals(3, targetDb.rowCount("war_members"))
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `缺失 members_csv 允许导入且二次导入幂等`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)
        val zip = BackupTestSupport.zipEntries(
            listOf(
                "events.csv" to BackupCsvCodec.encodeEvents(content.events),
                "roster.csv" to BackupCsvCodec.encodeRoster(content.roster),
                "meta.json" to BackupMetaCodec.encode(requireNotNull(content.meta)),
            ),
        )
        val parsed = BackupTestSupport.readSuccess(repository, java.io.ByteArrayInputStream(zip))
        assertTrue(parsed.members.isEmpty())

        val targetDb = TestDatabase.create()
        try {
            val targetRepository = BackupTestSupport.repository(targetDb)
            val first = targetRepository.importBackup(parsed)
            assertEquals("缺成员数据仍导入场次", 2, first.insertedEvents)
            assertEquals("场次没有成员行", 0, targetDb.rowCount("war_members"))
            assertEquals("花名册仍可还原", 2, targetDb.rowCount("roster_entries"))

            // PRD 6.9：汇总由成员行现算，缺成员数据时 0 星 / 0%。
            val exportedAgain = BackupTestSupport.exportContent(targetRepository)
            assertTrue(exportedAgain.events.all { it.clanTotalStars == 0 && it.clanTotalDestruction == "0%" })

            // 同一份备份第二次导入必须仍然幂等（内容匹配按「现算汇总」口径）。
            val second = targetRepository.importBackup(parsed)
            assertEquals(0, second.insertedEvents)
            assertEquals(2, second.skippedSameEvents)
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `缺失 events_csv 被拒绝`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)
        val zip = BackupTestSupport.zipEntries(
            listOf(
                "members.csv" to BackupCsvCodec.encodeMembers(content.members),
                "roster.csv" to BackupCsvCodec.encodeRoster(content.roster),
            ),
        )

        val outcome = BackupTestSupport.readOutcome(repository, zip)

        assertTrue(outcome is BackupParseOutcome.Failure)
        assertEquals(BackupFailureReason.MISSING_EVENTS_CSV, (outcome as BackupParseOutcome.Failure).reason)
        assertEquals(2, db.rowCount("war_events"))
    }

    @Test
    fun `损坏事件行整体拒绝且不改本地数据`() = runBlocking {
        seedBackupFixture(db)
        val before = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository))
        val brokenZip = BackupTestSupport.zipEntries(
            listOf(
                "events.csv" to
                    "\uFEFF事件ID,事件名,类型,轮次,总星数,总摧毁率,是否样例,创建时间\n" +
                    "BROKEN,0260301,war,0\n",
            ),
        )

        val outcome = BackupTestSupport.readOutcome(repository, brokenZip)

        assertTrue("坏 CSV 必须整体拒绝", outcome is BackupParseOutcome.Failure)
        assertEquals(BackupFailureReason.INVALID_CSV, (outcome as BackupParseOutcome.Failure).reason)
        assertEquals("本地数据一字不动", before, BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository)))
    }

    @Test
    fun `新成员同名按四六幺规则追加后缀`() = runBlocking {
        val content = BackupContent(
            events = listOf(
                BackupTestSupport.backupEvent(eventKey = "BK-A", eventName = "0260301"),
                BackupTestSupport.backupEvent(eventKey = "BK-B", eventName = "0260302"),
            ),
            members = listOf(
                BackupTestSupport.backupMember(eventKey = "BK-A", memberKey = "K-A", playerName = "余味"),
                BackupTestSupport.backupMember(eventKey = "BK-B", memberKey = "K-B", playerName = "余味"),
            ),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals(2, result.insertedEvents)
        assertEquals(2, result.createdMembers)
        val members = db.memberDao().getAllOrdered()
        assertEquals(2, members.size)
        assertEquals("同名前缀相同，第二个必须追加后缀", setOf("余味", "余味1"), members.map { it.canonicalName }.toSet())
        val memberA = requireNotNull(db.memberDao().getByKey("K-A"))
        val memberB = requireNotNull(db.memberDao().getByKey("K-B"))
        assertEquals("余味", memberA.canonicalName)
        assertEquals("余味1", memberB.canonicalName)
        val warMemberA = db.warMemberDao().getByEvent("BK-A").single()
        val warMemberB = db.warMemberDao().getByEvent("BK-B").single()
        assertEquals(memberA.id, warMemberA.memberId)
        assertEquals(memberB.id, warMemberB.memberId)
        assertTrue("两个同名成员必须是两个身份", warMemberA.memberId != warMemberB.memberId)
    }

    @Test
    fun `无成员ID时按 canonicalName 唯一命中复用本机身份`() = runBlocking {
        val localMemberId = db.insertMember(TestData.member(canonicalName = "余味", key = "local-key"))
        val content = BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "BK-C", eventName = "0260301")),
            members = listOf(
                BackupTestSupport.backupMember(
                    eventKey = "BK-C",
                    memberKey = "OTHER-DEVICE-KEY",
                    playerName = "余味",
                    rawName = "余味",
                ),
            ),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals(1, result.insertedEvents)
        assertEquals("唯一同名命中应复用本机身份，不新建", 0, result.createdMembers)
        assertEquals(1, db.rowCount("members"))
        val warMember = db.warMemberDao().getByEvent("BK-C").single()
        assertEquals(localMemberId, warMember.memberId)
        assertEquals("本机 Member.key 不得被备份 key 覆盖", "local-key", db.memberDao().getById(localMemberId)!!.key)
    }

    @Test
    fun `pending_rawStars_空刀与联赛单刀逐项落库`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)
        val targetDb = TestDatabase.create()
        try {
            val targetRepository = BackupTestSupport.repository(targetDb)
            targetRepository.importBackup(content)

            val warMembers = targetDb.warMemberDao().getByEvent("0260301").sortedBy { it.rank }
            assertEquals(listOf(1, 2), warMembers.map { it.rank })
            assertEquals(listOf("confirmed", "pending"), warMembers.map { it.linkStatus })
            assertEquals(listOf(3, 2), warMembers.map { it.totalStars })
            assertEquals(listOf("余味", "余味1"), warMembers.map { it.rawName })

            val firstAttacks = targetDb.attackDao().getByWarMember(warMembers[0].id)
            assertEquals(listOf(1, 2), firstAttacks.map { it.attackOrder })
            assertEquals(listOf(100, 0), firstAttacks.map { it.destruction })
            assertEquals(listOf(1, null), firstAttacks.map { it.opponentRank })
            assertEquals(listOf(3, null), firstAttacks.map { it.rawStars })

            val secondAttacks = targetDb.attackDao().getByWarMember(warMembers[1].id)
            assertEquals(listOf(75, 50), secondAttacks.map { it.destruction })
            assertEquals(listOf(2, null), secondAttacks.map { it.opponentRank })
            assertEquals(listOf(2, null), secondAttacks.map { it.rawStars })

            val leagueMember = targetDb.warMemberDao().getByEvent("1260301").single()
            val leagueAttacks = targetDb.attackDao().getByWarMember(leagueMember.id)
            assertEquals("联赛只有一刀", 1, leagueAttacks.size)
            assertEquals(1, leagueAttacks.single().attackOrder)
            assertEquals(60, leagueAttacks.single().destruction)
            assertEquals(3, leagueAttacks.single().opponentRank)
            assertEquals(1, leagueAttacks.single().rawStars)

            // 空刀占位与「未记录」不同：destruction=0 行必须是真实行，而不是缺失。
            assertFalse(firstAttacks.isEmpty())
            assertNotNull(firstAttacks.first { it.attackOrder == 2 })
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `空 events 备份拒绝导入且无副作用`() = runBlocking {
        seedBackupFixture(db)
        val before = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository))
        val empty = BackupContent(events = emptyList(), members = emptyList(), roster = emptyList())

        val preview = repository.previewImport(empty)
        assertEquals(0, preview.newEventCount)
        assertTrue("空备份预览必须给出提示", preview.warnings.any { it.contains("没有战报数据") })

        val failure = runCatching { repository.importBackup(empty) }.exceptionOrNull()

        assertTrue(
            "空 events.csv 必须被拒绝（FR-8.2），实际：${failure ?: "导入成功"}",
            failure is com.cocwar.next.domain.backup.BackupImportException,
        )
        assertEquals("拒绝导入不得写库", before, BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository)))
        assertTrue(
            "拒绝导入不应产生自动备份副作用",
            !BackupTestSupport.backupDirectory().exists() ||
                BackupTestSupport.backupDirectory().listFiles().isNullOrEmpty(),
        )
    }

    @Test
    fun `导入保留空成员的进攻占位语义`() = runBlocking {
        // 直接构造一份带「空刀占位 + 未记录对手」的备份，逐字段断言落库。
        val content = BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "BK-D", eventName = "0260301")),
            members = listOf(
                BackupTestSupport.backupMember(
                    eventKey = "BK-D",
                    memberKey = "K-D",
                    playerName = "余味",
                    totalStars = 0,
                    attack1 = BackupAttackRow(destruction = 0, opponentRank = null, rawStars = null),
                    attack2 = BackupAttackRow(destruction = 0, opponentRank = null, rawStars = null),
                    linkStatus = LinkStatus.PENDING,
                ),
            ),
            roster = emptyList(),
        )

        repository.importBackup(content)

        val warMember = db.warMemberDao().getByEvent("BK-D").single()
        assertEquals("pending", warMember.linkStatus)
        val attacks = db.attackDao().getByWarMember(warMember.id)
        assertEquals(listOf(0, 0), attacks.map { it.destruction })
        assertEquals(listOf(null, null), attacks.map { it.opponentRank })
        assertEquals(listOf(null, null), attacks.map { it.rawStars })
    }
}
