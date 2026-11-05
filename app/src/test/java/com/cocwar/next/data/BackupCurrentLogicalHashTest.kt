package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.model.Role
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 当前内容指纹 `BackupRepository.currentLogicalHash()` 测试（PRD 7.7 / FR-8.6）。
 *
 * 语义：只计算「当前全部业务内容」的规范化 hash——**不写文件、不记录导出、
 * 不更新 lastExport**；空库也有稳定 hash；排序变化（rank / sortOrder）必须改变指纹。
 */
@RunWith(AndroidJUnit4::class)
class BackupCurrentLogicalHashTest {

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
    fun `空库 hash 稳定且为小写十六进制`() = runBlocking {
        val first = repository.currentLogicalHash()
        val second = repository.currentLogicalHash()

        assertEquals("空库两次调用必须稳定", first, second)
        assertTrue("SHA-256 小写 hex：$first", Regex("^[0-9a-f]{64}$").matches(first))
    }

    @Test
    fun `数据变化后 hash 变化且与导出 meta 一致`() = runBlocking {
        val emptyHash = repository.currentLogicalHash()
        seedFixture()

        val output = ByteArrayOutputStream()
        repository.exportBackup(output, "0.6.1-test")
        val exported = BackupTestSupport.readSuccess(
            repository,
            ByteArrayInputStream(output.toByteArray()),
        )
        val exportedHash = requireNotNull(exported.meta).logicalHash

        assertEquals("当前指纹必须与导出 meta.logicalHash 同源", exportedHash, repository.currentLogicalHash())
        assertNotEquals("有数据后必须与空库不同", emptyHash, repository.currentLogicalHash())
    }

    @Test
    fun `增加数据后 hash 改变删除后恢复原值`() = runBlocking {
        seedFixture()
        val before = repository.currentLogicalHash()

        db.warEventDao().insert(TestEntities.warEvent(id = "extra-event", createdAt = TestData.MARCH_2026_MID))
        val withExtra = repository.currentLogicalHash()
        assertNotEquals(before, withExtra)

        db.warEventDao().deleteById("extra-event")
        assertEquals("内容回到原状时指纹必须恢复（不掺时间戳）", before, repository.currentLogicalHash())
    }

    @Test
    fun `花名册排序变化会改变指纹`() = runBlocking {
        seedFixture()
        val before = repository.currentLogicalHash()
        val entry = requireNotNull(db.rosterDao().getEntry(memberA))

        db.rosterDao().update(entry.copy(sortOrder = entry.sortOrder + 512))

        assertNotEquals("PRD 7.7：排序参与指纹", before, repository.currentLogicalHash())
    }

    @Test
    fun `成员星数变化会改变指纹`() = runBlocking {
        seedFixture()
        val before = repository.currentLogicalHash()

        db.openHelper.writableDatabase.execSQL("UPDATE war_members SET total_stars = total_stars + 1")

        assertNotEquals(before, repository.currentLogicalHash())
    }

    @Test
    fun `计算指纹不写文件也不产生自动备份`() = runBlocking {
        seedFixture()

        repository.currentLogicalHash()
        repository.currentLogicalHash()

        val directory = BackupTestSupport.backupDirectory()
        assertTrue(
            "currentLogicalHash 不得写文件（不触发 pre_import_*.zip）",
            !directory.exists() || directory.listFiles().isNullOrEmpty(),
        )
    }

    @Test
    fun `计算指纹只读不修改数据库`() = runBlocking {
        seedFixture()
        val tables = listOf("war_events", "members", "war_members", "attacks", "roster_entries")
        val before = tables.map { table -> table to db.rowCount(table) }
        val contentBefore = BackupTestSupport.stripMeta(
            BackupTestSupport.readSuccess(
                repository,
                ByteArrayInputStream(BackupTestSupport.exportBytes(repository)),
            ),
        )

        repository.currentLogicalHash()

        assertEquals(before, tables.map { table -> table to db.rowCount(table) })
        assertEquals(
            contentBefore,
            BackupTestSupport.stripMeta(
                BackupTestSupport.readSuccess(
                    repository,
                    ByteArrayInputStream(BackupTestSupport.exportBytes(repository)),
                ),
            ),
        )
    }

    @Test
    fun `空库计算指纹无文件副作用`() = runBlocking {
        repository.currentLogicalHash()

        val directory = BackupTestSupport.backupDirectory()
        assertTrue(
            "空库也不得产生文件",
            !directory.exists() || directory.listFiles().isNullOrEmpty(),
        )
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private var memberA: Long = 0L

    private suspend fun seedFixture() {
        memberA = db.insertMember(TestData.member(canonicalName = "余味", key = "key-yuwei"))
        val memberB = db.insertMember(TestData.member(canonicalName = "余味1", key = "key-yuwei1"))
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberA,
                role = Role.LEADER.wireValue,
                joinedAt = TestData.MARCH_2026_START,
                sortOrder = 1024,
            ),
        )
        db.rosterDao().insert(
            RosterEntryEntity(
                memberId = memberB,
                role = Role.ELDER.wireValue,
                joinedAt = null,
                sortOrder = 2048,
            ),
        )
        db.warEventDao().insert(TestEntities.warEvent(id = "evt-1", createdAt = TestData.MARCH_2026_START))
        db.warMemberDao().insert(
            TestEntities.warMember(
                eventId = "evt-1",
                memberId = memberA,
                rank = 1,
                rawName = "余味",
                playerName = "余味",
                totalStars = 3,
            ),
        )
    }
}
