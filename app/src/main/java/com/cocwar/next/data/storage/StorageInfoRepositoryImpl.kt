package com.cocwar.next.data.storage

import android.content.Context
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.domain.storage.StorageInfo
import com.cocwar.next.domain.storage.StorageInfoRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 本地存储信息实现（PRD FR-8.7）。
 *
 * 统计口径：
 * - [StorageInfo.databaseBytes]：Room 实际库文件（**`coc_war_tool.db`**，取自
 *   [WarToolDatabase.DB_NAME]）+ 同目录的 `-wal` / `-shm`（WAL 模式下未 checkpoint 的数据也占空间）；
 * - [StorageInfo.backupBytes]：应用私有备份目录（**复用 [BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY]**，
 *   含手动导出留档与 `pre_import_*.zip` 自动备份），递归求和；
 * - [StorageInfo.screenshotBytes]：截图图库目录（M6-B 图库尚未启用，目录不存在即为 0）；
 *   未来图库上线后沿用同一目录名即可被统计。
 *
 * 容错：所有文件系统探测都 `runCatching`，**IO 异常/权限问题返回 0 而不是崩溃**——
 * 存储信息页只是诊断信息，不能因为某个文件读不到就白屏。
 * 本实现只读：不创建目录、不写文件、不改库。
 */
@Singleton
class StorageInfoRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : StorageInfoRepository {

    override suspend fun load(): StorageInfo = withContext(Dispatchers.IO) {
        StorageInfo(
            databaseBytes = databaseBytes(),
            backupBytes = directoryBytes(File(context.filesDir, BackupRepositoryImpl.AUTO_BACKUP_DIRECTORY)),
            screenshotBytes = directoryBytes(File(context.filesDir, SCREENSHOT_DIRECTORY_NAME)),
            // PRD FR-7.7：溯源图与截图分目录，单独统计，用户才知道识别在占多少空间。
            traceBytes = directoryBytes(File(context.filesDir, TRACE_DIRECTORY_NAME)),
        )
    }

    /** 数据库本体 + `-wal` + `-shm` 一起统计（WAL 模式下三者共同构成真实占用）。 */
    private fun databaseBytes(): Long {
        val databaseFile = context.getDatabasePath(WarToolDatabase.DB_NAME)
        return fileBytes(databaseFile) +
            fileBytes(File(databaseFile.path + WAL_SUFFIX)) +
            fileBytes(File(databaseFile.path + SHM_SUFFIX))
    }

    private fun fileBytes(file: File): Long = runCatching {
        if (file.isFile) file.length() else 0L
    }.getOrDefault(0L)

    private fun directoryBytes(directory: File): Long = runCatching {
        if (!directory.isDirectory) {
            0L
        } else {
            directory.walkTopDown()
                .filter(File::isFile)
                .sumOf { file -> fileBytes(file) }
        }
    }.getOrDefault(0L)

    companion object {
        /**
         * 截图图库目录（相对 `filesDir`）。
         *
         * M6-B 图库尚未实现，所以目录不存在、统计自然为 0；将来图库写入该目录后
         * 无需改本类即可被统计。不得与备份目录混用。
         */
        internal const val SCREENSHOT_DIRECTORY_NAME: String = "screenshots"

        /** 上传行溯源图目录（PRD FR-7.7），相对 `filesDir`。 */
        internal const val TRACE_DIRECTORY_NAME: String = "traces"

        private const val WAL_SUFFIX: String = "-wal"
        private const val SHM_SUFFIX: String = "-shm"
    }
}
