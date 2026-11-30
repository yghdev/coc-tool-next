package com.cocwar.next.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.backup.BackupExportResult
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupLogicalHash
import com.cocwar.next.domain.backup.BackupMeta
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupReader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 备份导出的一致性契约（PRD 7.3 / 7.7 / FR-8.6）：ZIP 里的行与 `meta.logicalHash` / `counts`
 * 必须来自**同一个快照**，否则备份会「看起来正常但 hash 对不上」，而 ZIP 是本产品唯一数据后路。
 *
 * [BackupRepositoryImpl] 现在把「读 5 张表 → 组装行 → 算 logicalHash」整段放进一个 Room 事务；
 * 本测试从导出产物反向验证这条契约：把 ZIP 读回来重算 hash，必须与 meta 里的完全一致，
 * 且与 `currentLogicalHash()`（另一个走同一事务的入口）一致。
 *
 * 不构造并发交错（JVM 单测里不可靠），只锁可复现的算术与读写路径。
 */
@RunWith(AndroidJUnit4::class)
class BackupSnapshotConsistencyTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: BackupRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = BackupRepositoryImpl(
            context = ApplicationProvider.getApplicationContext<Context>(),
            database = db,
            warEventDao = db.warEventDao(),
            memberDao = db.memberDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            rosterDao = db.rosterDao(),
            recognitionTraceDao = db.recognitionTraceDao(),
            clock = { FIXED_NOW },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `空库允许导出且 hash 与当前指纹一致，但读回被拒绝`() = runBlocking {
        val hash = repository.currentLogicalHash()
        assertEquals("空库同一内容必须稳定", hash, repository.currentLogicalHash())

        val (result, bytes) = exportToBuffer()

        assertEquals("空库导出的 meta.hash 必须等于当前指纹", hash, result.logicalHash)
        assertEquals(0, result.eventCount)
        assertEquals(0, result.memberRowCount)
        assertEquals(0, result.rosterCount)
        val outcome = BackupReader.read(ByteArrayInputStream(bytes))
        assertTrue("空备份可导出，但读回必须被拒绝（PRD FR-8.2 / 7.1）", outcome is BackupParseOutcome.Failure)
        assertEquals(
            "空 events.csv 的拒绝原因必须是 EMPTY_EVENTS_CSV",
            BackupFailureReason.EMPTY_EVENTS_CSV,
            (outcome as BackupParseOutcome.Failure).reason,
        )
    }

    @Test
    fun `导出 ZIP 的行内容与 meta 的 hash 及计数同源`() = runBlocking {
        seed()

        val exported = export()
        val counts = requireNotNull(exported.meta.counts) { "meta 必须包含 counts（PRD 7.3）" }

        assertEquals("ZIP 内 meta.logicalHash 必须等于对行重算的 hash", exported.logicalHash, exported.recomputedHash)
        assertEquals("meta.logicalHash 必须等于当前指纹", exported.logicalHash, repository.currentLogicalHash())
        assertEquals("meta.counts.events 必须等于实际导出行数", 1, counts.events)
        assertEquals("meta.counts.members 必须等于实际导出行数", 1, counts.members)
        assertEquals("meta.counts.roster 必须等于实际导出行数", 1, counts.roster)
        assertEquals(1, exported.result.eventCount)
        assertEquals(1, exported.result.memberRowCount)
        assertEquals(1, exported.result.rosterCount)
        assertEquals(FIXED_NOW, exported.meta.exportedAt)
    }

    @Test
    fun `内容变化后指纹随之变化`() = runBlocking {
        val warMemberId = seed()
        val before = repository.currentLogicalHash()

        db.attackDao().insert(
            TestEntities.attack(warMemberId = warMemberId, attackOrder = 2, destruction = 50),
        )

        assertNotEquals("新增进攻必须改变逻辑指纹", before, repository.currentLogicalHash())
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    /** 写入一场最小但完整的战报，返回本场第一个 war_members.id。 */
    private suspend fun seed(): Long {
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1", clanTotalStars = 3))
        val memberId = db.memberDao().insert(TestEntities.member(canonicalName = "余味"))
        val warMemberId = db.warMemberDao().insert(
            TestEntities.warMember(eventId = "evt-1", memberId = memberId, rank = 1, totalStars = 3),
        )
        db.attackDao().insert(
            TestEntities.attack(warMemberId = warMemberId, attackOrder = 1, destruction = 100),
        )
        db.rosterDao().insert(TestEntities.rosterEntry(memberId = memberId))
        return warMemberId
    }

    private class Exported(
        val result: BackupExportResult,
        val meta: BackupMeta,
        val recomputedHash: String,
    ) {
        val logicalHash: String get() = result.logicalHash
    }

    /** 只导出、不回读（空库导出的存档不允许再被导入，读回必然失败）。 */
    private suspend fun exportToBuffer(): Pair<BackupExportResult, ByteArray> {
        val buffer = ByteArrayOutputStream()
        val result = repository.exportBackup(buffer, appVersion = "0.10.2")
        return result to buffer.toByteArray()
    }

    private suspend fun export(): Exported {
        val (result, bytes) = exportToBuffer()
        val outcome = BackupReader.read(ByteArrayInputStream(bytes))
        assertTrue("导出的 ZIP 必须能被重新读回，实际 $outcome", outcome is BackupParseOutcome.Success)
        val content = (outcome as BackupParseOutcome.Success).content
        return Exported(
            result = result,
            meta = requireNotNull(content.meta) { "导出内容必须带 meta（PRD 7.3）" },
            recomputedHash = BackupLogicalHash.compute(content),
        )
    }

    private companion object {
        const val FIXED_NOW: Long = 1_790_300_000_000L
    }
}
