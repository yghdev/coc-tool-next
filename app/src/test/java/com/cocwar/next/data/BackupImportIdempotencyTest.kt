package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.backup.AutoBackupFailedException
import com.cocwar.next.domain.backup.BackupParseOutcome
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.File

/**
 * 备份导入幂等、清空后导入与自动备份测试（PRD FR-8.2 / 8.3 / 8.8 / RL-13）。
 *
 * 核心承诺：同一份备份导入两次，第二次「新增 0 / 相同 N / 冲突 0」且库内业务内容零变化。
 */
@RunWith(AndroidJUnit4::class)
class BackupImportIdempotencyTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: BackupRepositoryImpl
    private var now: Long = BackupTestSupport.FIXED_NOW

    @Before
    fun setUp() {
        BackupTestSupport.cleanAutoBackupDir()
        now = BackupTestSupport.FIXED_NOW
        db = TestDatabase.create()
        repository = BackupTestSupport.repository(db) { now }
    }

    @After
    fun tearDown() {
        db.close()
        BackupTestSupport.cleanAutoBackupDir()
    }

    @Test
    fun `RL-13 同一份备份连续导入两次第二次零变化`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)

        val targetDb = TestDatabase.create()
        try {
            val targetRepository = BackupTestSupport.repository(targetDb) { now }
            val first = targetRepository.importBackup(content)
            assertEquals(2, first.insertedEvents)
            assertEquals(2, first.createdMembers)
            assertEquals(2, first.createdRosterEntries)

            val snapshotBefore = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(targetRepository))

            val second = targetRepository.importBackup(content)
            assertEquals("第二次导入不得新增场次", 0, second.insertedEvents)
            assertEquals(2, second.skippedSameEvents)
            assertEquals(0, second.adoptedConflictEvents)
            assertEquals(0, second.keptLocalConflictEvents)
            assertEquals("第二次导入不得新建身份", 0, second.createdMembers)
            assertEquals("第二次导入不得新增在册条目", 0, second.createdRosterEntries)

            val snapshotAfter = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(targetRepository))
            assertEquals("第二次导入后库内业务快照必须零变化", snapshotBefore, snapshotAfter)
            assertEquals(2, targetDb.rowCount("war_events"))
            assertEquals(3, targetDb.rowCount("war_members"))
            assertEquals("部落战 2×2 刀 + 联赛 1 刀 = 5", 5, targetDb.rowCount("attacks"))
        } finally {
            targetDb.close()
        }
    }

    @Test
    fun `清空后导入恢复备份内容且再次导入零变化`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)

        val cleared = repository.importBackup(content, clearExisting = true)

        assertEquals(2, cleared.insertedEvents)
        assertNotNull("清空后导入必须先自动备份（FR-8.3）", cleared.autoBackupFileName)
        val restored = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository))
        assertEquals(BackupTestSupport.stripMeta(content), restored)

        val again = repository.importBackup(content)
        assertEquals(0, again.insertedEvents)
        assertEquals(2, again.skippedSameEvents)
        assertEquals(restored, BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository)))
    }

    @Test
    fun `导入前自动备份生成可读文件`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)

        val result = repository.importBackup(content)

        val fileName = requireNotNull(result.autoBackupFileName)
        assertTrue("文件名必须是 pre_import_<ts>.zip", fileName.startsWith("pre_import_") && fileName.endsWith(".zip"))
        val backupFile = File(BackupTestSupport.backupDirectory(), fileName)
        assertTrue("自动备份文件必须真实存在", backupFile.isFile)
        val outcome = backupFile.inputStream().use { repository.readBackup(it) }
        assertTrue("自动备份必须是可读的合法备份（PRD 8.2）", outcome is BackupParseOutcome.Success)
    }

    @Test
    fun `空库导入不生成自动备份`() = runBlocking {
        val content = com.cocwar.next.domain.backup.BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "NEW-1", eventName = "0260301")),
            members = emptyList(),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertNull("空库导入不需要自动备份（FR-8.3）", result.autoBackupFileName)
        assertTrue(
            "空库导入不得创建任何自动备份文件",
            !BackupTestSupport.backupDirectory().exists() ||
                BackupTestSupport.backupDirectory().listFiles().isNullOrEmpty(),
        )
        assertEquals(1, result.insertedEvents)
    }

    @Test
    fun `自动备份只保留最近五份`() = runBlocking {
        seedBackupFixture(db)
        val expectedNames = mutableListOf<String>()
        repeat(7) { index ->
            now = BackupTestSupport.FIXED_NOW + index * 1000L
            val info = requireNotNull(repository.autoBackupBeforeDangerousOperation())
            expectedNames += info.fileName
            assertEquals(2, info.eventCount)
            assertEquals(now, info.createdAt)
        }

        val files = BackupTestSupport.backupDirectory()
            .listFiles { file -> file.isFile && file.name.startsWith("pre_import_") }
            .orEmpty()
            .map { it.name }
            .sorted()
        assertEquals("只保留最近 5 份（FR-8.3）", 5, files.size)
        assertEquals(expectedNames.takeLast(5).sorted(), files)
    }

    @Test
    fun `自动备份失败时中止导入且不写库`() = runBlocking {
        seedBackupFixture(db)
        val before = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository))
        // 用同名普通文件占住 backups 目录位置，使自动备份目录无法创建。
        val backupsPath = BackupTestSupport.backupDirectory()
        backupsPath.parentFile?.mkdirs()
        backupsPath.writeText("blocker")
        val content = com.cocwar.next.domain.backup.BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "NEW-1", eventName = "0260302")),
            members = emptyList(),
            roster = emptyList(),
        )
        try {
            val failure = runCatching { repository.importBackup(content) }.exceptionOrNull()

            assertTrue(
                "自动备份失败必须抛 AutoBackupFailedException，实际：${failure ?: "导入成功"}",
                failure is AutoBackupFailedException,
            )
            assertEquals(2, db.rowCount("war_events"))
            assertEquals(before, BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository)))
        } finally {
            backupsPath.delete()
        }
    }

    @Test
    fun `countLocalEvents 随库内数据变化`() = runBlocking {
        assertEquals(0, repository.countLocalEvents())
        seedBackupFixture(db)
        assertEquals(2, repository.countLocalEvents())
    }

    @Test
    fun `导入写入失败时整体回滚且本地数据不变`() = runBlocking {
        seedBackupFixture(db)
        val before = BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository))
        // 同一场里两行 rank 相同：Reader 会拒绝这种备份，但直接调用 importBackup 时
        // 必须由数据库唯一索引兜底，并在事务内整体回滚（PRD 8.2 写入原子性）。
        val invalid = com.cocwar.next.domain.backup.BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "BK-BAD", eventName = "0260302")),
            members = listOf(
                BackupTestSupport.backupMember(eventKey = "BK-BAD", rank = 1, memberKey = "K-1", playerName = "甲"),
                BackupTestSupport.backupMember(eventKey = "BK-BAD", rank = 1, memberKey = "K-2", playerName = "乙"),
            ),
            roster = emptyList(),
        )

        val failure = runCatching { repository.importBackup(invalid) }.exceptionOrNull()

        assertTrue(
            "期望 BackupImportException，实际：${failure ?: "导入成功"}",
            failure is com.cocwar.next.domain.backup.BackupImportException,
        )
        assertEquals("失败不得新增场次", 2, db.rowCount("war_events"))
        assertEquals("失败不得新增成员", 2, db.rowCount("members"))
        assertEquals(before, BackupTestSupport.stripMeta(BackupTestSupport.exportContent(repository)))
    }
}
