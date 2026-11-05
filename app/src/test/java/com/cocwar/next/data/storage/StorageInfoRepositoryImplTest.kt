package com.cocwar.next.data.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.TestEntities
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.storage.StorageInfo
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 存储信息实现测试（PRD FR-8.7）。
 *
 * 覆盖：实际 Room 库名 + `-wal`/`-shm` 求和、备份目录递归累加（复用自动备份目录常量）、
 * 截图目录缺失/存在、路径异常不崩溃、幂等与只读（不创建/不修改文件）。
 */
@RunWith(AndroidJUnit4::class)
class StorageInfoRepositoryImplTest {

    private lateinit var context: Context
    private lateinit var repository: StorageInfoRepositoryImpl

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cleanUpFileSystem()
        repository = StorageInfoRepositoryImpl(context)
    }

    @After
    fun tearDown() {
        cleanUpFileSystem()
    }

    @Test
    fun `无任何文件时三项均为零`() = runBlocking {
        val info = repository.load()

        assertEquals(StorageInfo(0L, 0L, 0L), info)
        assertEquals(0L, info.totalBytes)
    }

    @Test
    fun `使用实际库名 coc_war_tool_db 统计数据库文件`() = runBlocking {
        assertEquals("coc_war_tool.db", WarToolDatabase.DB_NAME)
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(ByteArray(100))

        val info = repository.load()

        assertEquals("必须统计 WarToolDatabase.DB_NAME 对应的真实库文件", 100L, info.databaseBytes)
        assertTrue(context.getDatabasePath("war_tool.db").path != databaseFile.path)
    }

    @Test
    fun `数据库大小包含 wal 与 shm`() = runBlocking {
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(ByteArray(100))
        File(databaseFile.path + "-wal").writeBytes(ByteArray(20))
        File(databaseFile.path + "-shm").writeBytes(ByteArray(10))

        assertEquals(130L, repository.load().databaseBytes)
    }

    @Test
    fun `真实 Room 库写入后数据库占用大于零`() = runBlocking {
        val database = WarToolDatabase.create(context)
        try {
            database.warEventDao().insert(TestEntities.warEvent(id = "evt-1"))
            assertTrue("库文件必须真实存在", context.getDatabasePath(WarToolDatabase.DB_NAME).isFile)

            val info = repository.load()

            assertTrue("空库/写入后数据库占用必须 > 0，实际 ${info.databaseBytes}", info.databaseBytes > 0L)
        } finally {
            database.close()
        }
    }

    @Test
    fun `备份目录多文件与子目录递归累加`() = runBlocking {
        val backups = File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).apply { mkdirs() }
        File(backups, "pre_import_1.zip").writeBytes(ByteArray(100))
        val nested = File(backups, "manual").apply { mkdirs() }
        File(nested, "coc_war_backup.zip").writeBytes(ByteArray(50))

        val info = repository.load()

        assertEquals("备份占用必须递归求和", 150L, info.backupBytes)
    }

    @Test
    fun `备份目录不存在时返回零`() = runBlocking {
        assertTrue(!File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).exists())

        assertEquals(0L, repository.load().backupBytes)
    }

    @Test
    fun `截图目录缺失时返回零`() = runBlocking {
        assertTrue(!File(context.filesDir, StorageInfoRepositoryImpl.SCREENSHOT_DIRECTORY_NAME).exists())

        assertEquals(0L, repository.load().screenshotBytes)
    }

    @Test
    fun `截图目录存在时累加占用`() = runBlocking {
        val screenshots = File(context.filesDir, StorageInfoRepositoryImpl.SCREENSHOT_DIRECTORY_NAME)
            .apply { mkdirs() }
        File(screenshots, "a.png").writeBytes(ByteArray(42))
        File(screenshots, "b.jpg").writeBytes(ByteArray(8))

        assertEquals(50L, repository.load().screenshotBytes)
    }

    @Test
    fun `目录位置被普通文件占用时不崩溃且返回零`() = runBlocking {
        File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).writeBytes(ByteArray(7))
        File(context.filesDir, StorageInfoRepositoryImpl.SCREENSHOT_DIRECTORY_NAME)
            .writeBytes(ByteArray(9))

        val info = repository.load()

        assertEquals("路径异常按 0 处理，不崩溃", 0L, info.backupBytes)
        assertEquals(0L, info.screenshotBytes)
    }

    @Test
    fun `load 幂等且三项互不串`() = runBlocking {
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(ByteArray(100))
        File(databaseFile.path + "-wal").writeBytes(ByteArray(20)) // 120
        File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).apply { mkdirs() }
            .resolve("a.zip").writeBytes(ByteArray(50)) // 50
        File(context.filesDir, StorageInfoRepositoryImpl.SCREENSHOT_DIRECTORY_NAME).apply { mkdirs() }
            .resolve("a.png").writeBytes(ByteArray(25)) // 25

        val first = repository.load()
        val second = repository.load()

        assertEquals(first, second)
        assertEquals(120L, first.databaseBytes)
        assertEquals(50L, first.backupBytes)
        assertEquals(25L, first.screenshotBytes)
        assertEquals(195L, first.totalBytes)
        assertNotEquals(0L, first.totalBytes)
    }

    @Test
    fun `读取不修改文件系统`() = runBlocking {
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeBytes(ByteArray(30))
        File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).apply { mkdirs() }
            .resolve("a.zip").writeBytes(ByteArray(10))
        val before = fileSystemSnapshot()

        repository.load()

        assertEquals(before, fileSystemSnapshot())
    }

    @Test
    fun `即使数据库父目录不存在也不崩溃`() = runBlocking {
        // 首次启动、数据库尚未创建：getDatabasePath 只是拼路径，不创建目录。
        val info = repository.load()

        assertEquals(0L, info.databaseBytes)
    }

    // ------------------------------------------------------------------
    // fixture
    // ------------------------------------------------------------------

    private fun cleanUpFileSystem() {
        context.deleteDatabase(WarToolDatabase.DB_NAME)
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        databaseFile.delete()
        File(databaseFile.path + "-wal").delete()
        File(databaseFile.path + "-shm").delete()
        File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY).deleteRecursively()
        File(context.filesDir, StorageInfoRepositoryImpl.SCREENSHOT_DIRECTORY_NAME).deleteRecursively()
    }

    /** 文件路径 → 大小 的不可变快照（用于断言只读）。 */
    private fun fileSystemSnapshot(): Map<String, Long> {
        val files = mutableMapOf<String, Long>()
        context.filesDir.walkTopDown().filter { it.isFile }.forEach { files[it.path] = it.length() }
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        listOf(databaseFile, File(databaseFile.path + "-wal"), File(databaseFile.path + "-shm"))
            .filter { it.isFile }
            .forEach { files[it.path] = it.length() }
        return files
    }
}
