package com.cocwar.next.data.repository

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.cocwar.next.BuildConfig
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.domain.backup.AutoBackupInfo
import com.cocwar.next.domain.backup.AutoBackupFailedException
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupExportResult
import com.cocwar.next.domain.backup.BackupImportException
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.BackupLogicalHash
import com.cocwar.next.domain.backup.BackupMeta
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupReader
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.backup.BackupWriter
import com.cocwar.next.domain.backup.CURRENT_BACKUP_FORMAT_VERSION
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 备份仓储实现（PRD FR-8.1 / 8.2 / 8.3 / 8.8）。
 *
 * 职责边界：
 * - 纯编解码/ZIP 读写交给 `domain/backup` 的 `BackupWriter` / `BackupReader`（PRD 7.1–7.3）；
 * - 本实现负责「DB ↔ 备份行模型」映射、四步匹配、写入事务与自动备份文件管理；
 * - `meta.json` 由本层构造（Writer 要求 meta 非空并原样写出）。
 *
 * 安全性（PRD 8.2）：导入先完整解析（[readBackup]，失败不写库），再在一个事务里写入；
 * 有本地数据时先写 `pre_import_<ts>.zip` 自动备份，失败即抛 [AutoBackupFailedException]
 * 且**不写库**（FR-8.3）。
 */
@Singleton
class BackupRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: WarToolDatabase,
    private val warEventDao: WarEventDao,
    private val memberDao: MemberDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val rosterDao: RosterDao,
    private val recognitionTraceDao: RecognitionTraceDao,
    private val clock: () -> Long = System::currentTimeMillis,
) : BackupRepository {

    override suspend fun countLocalEvents(): Int = warEventDao.countAll()

    /**
     * 当前全部业务内容的逻辑指纹（PRD 7.7 / FR-8.6）。
     *
     * 只做「读库 + 规范化 hash」：**不写文件、不记录导出、不更新 lastExport**，
     * 因此调用它不会污染备份提醒的「上次导出」状态；空库也返回稳定 hash。
     */
    override suspend fun currentLogicalHash(): String =
        inConsistentSnapshot { content -> BackupLogicalHash.compute(content) }

    /** 导出四文件 ZIP（PRD 7.1 / FR-8.1）；行序按主键升序，同内容两次导出 hash 相同。 */
    override suspend fun exportBackup(output: OutputStream, appVersion: String): BackupExportResult {
        val content = buildExportContent(appVersion)
        BackupWriter.write(content, output)
        val meta = requireNotNull(content.meta) { "导出内容必须构造 meta（PRD 7.3）" }
        return BackupExportResult(
            eventCount = content.events.size,
            memberRowCount = content.members.size,
            rosterCount = content.roster.size,
            logicalHash = requireNotNull(meta.logicalHash) { "导出 meta 必须包含 logicalHash（PRD 7.7）" },
            exportedAt = requireNotNull(meta.exportedAt) { "导出 meta 必须包含 exportedAt（PRD 7.3）" },
        )
    }

    /** 防御式读取委托给纯实现（PRD 7.1）；失败时绝不返回半份 content。 */
    override suspend fun readBackup(input: InputStream): BackupParseOutcome = BackupReader.read(input)

    /** 预览只读本地数据（PRD FR-8.2）；`adoptBackupEventKeys` 只影响正式导入，不改预览计数。 */
    override suspend fun previewImport(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
    ): BackupImportPreview = newMatcher().preview(content, adoptBackupEventKeys)

    override suspend fun importBackup(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
        clearExisting: Boolean,
    ): BackupImportResult {
        // PRD FR-8.2：空 events.csv 必须拒绝（模型允许空库导出，但导入必须是非空备份）。
        // 在自动备份之前校验：拒绝时不产生任何副作用。
        if (content.events.isEmpty()) {
            throw BackupImportException("备份中未包含任何战报数据，已拒绝导入（PRD FR-8.2）")
        }
        // PRD FR-8.3：本地有数据时先自动备份；失败抛异常且尚未开始任何写库。
        val autoBackup = autoBackupBeforeDangerousOperation()
        val result = try {
            database.withTransaction {
                BackupImporter(
                    warEventDao = warEventDao,
                    memberDao = memberDao,
                    warMemberDao = warMemberDao,
                    attackDao = attackDao,
                    rosterDao = rosterDao,
                    traceDao = recognitionTraceDao,
                    clock = clock,
                ).importInTransaction(
                    content = content,
                    adoptBackupEventKeys = adoptBackupEventKeys,
                    clearExisting = clearExisting,
                    matcher = newMatcher(),
                )
            }
        } catch (exception: BackupImportException) {
            throw exception
        } catch (exception: SQLiteConstraintException) {
            throw BackupImportException("备份导入写入失败，已整体回滚", exception)
        } catch (exception: IllegalArgumentException) {
            throw BackupImportException(
                "备份内容不符合数据约束，已整体回滚：${exception.message}",
                exception,
            )
        }
        return result.copy(autoBackupFileName = autoBackup?.fileName)
    }

    /**
     * 危险操作前自动备份（PRD FR-8.3 / 8.8）：空库返回 null；写失败即中止。
     *
     * 文件写完后按 8.2「备份可验证」再读回校验一次，失败同样视为自动备份失败；
     * 目录内只保留最近 [AUTO_BACKUP_KEEP] 份 `pre_import_*.zip`。
     */
    override suspend fun autoBackupBeforeDangerousOperation(): AutoBackupInfo? {
        val localEventCount = countLocalEvents()
        if (localEventCount == 0) return null
        val createdAt = clock()
        val directory = backupDirectory()
        val target = nextAutoBackupFile(directory, createdAt)
        try {
            FileOutputStream(target).use { output ->
                exportBackup(output, BuildConfig.VERSION_NAME)
            }
            verifyReadable(target)
        } catch (exception: Exception) {
            target.delete()
            throw AutoBackupFailedException(
                "导入前自动备份失败，已中止操作（PRD FR-8.3）：${exception.message}",
                exception,
            )
        }
        cleanupOldAutoBackups(directory)
        return AutoBackupInfo(
            fileName = target.name,
            eventCount = localEventCount,
            createdAt = createdAt,
        )
    }

    /** 读取三表行模型：导出与「当前指纹」共用，保证两者是同一份业务内容（调用方必须在事务里）。 */
    private suspend fun loadContentRows(): BackupContent = BackupSnapshotMapper.toContent(
        events = warEventDao.getAllOrdered(),
        members = memberDao.getAllOrdered(),
        warMembers = warMemberDao.getAllOrdered(),
        attacks = attackDao.getAllOrdered(),
        roster = rosterDao.getAllOrdered(),
    )

    /**
     * 在**一个** Room 事务里读完 5 张表并组装成不可变快照（PRD 7.7 / FR-8.6）。
     *
     * 为什么必须在一个事务里：5 次独立查询之间可能插进并发写入，导出的 ZIP 就会出现
     * 「行是旧的、meta.counts / logicalHash 是新的」这种自相矛盾内容 —— 而 ZIP 备份是
     * 本产品唯一的数据后路，hash 对不上等于后路不可验证。`androidx.room.withTransaction`
     * 把整段读放在同一连接的事务里执行，拿到的是同一个快照。
     *
     * 事务里**只做查询与内存组装**：ZIP 压缩与写盘由调用方在事务外完成，避免长事务锁库。
     */
    private suspend fun <T> inConsistentSnapshot(block: suspend (BackupContent) -> T): T =
        database.withTransaction { block(loadContentRows()) }

    /** 构造导出内容：三表行模型 + meta（counts / logicalHash，PRD 7.3 / 7.7）。 */
    private suspend fun buildExportContent(appVersion: String): BackupContent =
        inConsistentSnapshot { base ->
            val meta = BackupMeta(
                formatVersion = CURRENT_BACKUP_FORMAT_VERSION,
                app = BACKUP_APP_ID,
                appVersion = appVersion,
                exportedAt = clock(),
                counts = base.counts,
                logicalHash = BackupLogicalHash.compute(base),
            )
            // 空库（0 场）也允许导出：四文件只有表头（PRD 7.1）；导入侧由 Reader 拒绝空 events。
            base.copy(meta = meta)
        }

    private fun newMatcher(): BackupImportMatcher = BackupImportMatcher(
        warEventDao = warEventDao,
        memberDao = memberDao,
        warMemberDao = warMemberDao,
        attackDao = attackDao,
        rosterDao = rosterDao,
    )

    private fun backupDirectory(): File {
        val directory = File(context.filesDir, AUTO_BACKUP_DIRECTORY)
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw AutoBackupFailedException("无法创建自动备份目录：${directory.absolutePath}")
        }
        return directory
    }

    /** `pre_import_<ts>.zip`；同一毫秒内多次自动备份时加序号后缀，避免互相覆盖。 */
    private fun nextAutoBackupFile(directory: File, createdAt: Long): File {
        var index = 1
        var candidate = File(directory, "$AUTO_BACKUP_PREFIX$createdAt.zip")
        while (candidate.exists()) {
            index++
            candidate = File(directory, "$AUTO_BACKUP_PREFIX${createdAt}_$index.zip")
        }
        return candidate
    }

    /** PRD 8.2：备份写完后能重新打开且内容可解析，否则视为失败。 */
    private suspend fun verifyReadable(file: File) {
        val outcome = file.inputStream().use { input -> BackupReader.read(input) }
        if (outcome !is BackupParseOutcome.Success) {
            val message = (outcome as? BackupParseOutcome.Failure)?.message ?: "无法重新读取"
            throw AutoBackupFailedException("自动备份写入后校验失败：$message")
        }
    }

    /** PRD FR-8.3：只保留最近 [AUTO_BACKUP_KEEP] 份自动备份（按文件名时间戳）。 */
    private fun cleanupOldAutoBackups(directory: File) {
        val backups = directory.listFiles { file ->
            file.isFile && file.name.startsWith(AUTO_BACKUP_PREFIX) && file.name.endsWith(".zip")
        } ?: return
        backups
            .sortedWith(compareByDescending<File> { autoBackupTimestamp(it) }.thenByDescending { it.name })
            .drop(AUTO_BACKUP_KEEP)
            .forEach { it.delete() }
    }

    private fun autoBackupTimestamp(file: File): Long =
        file.name
            .removePrefix(AUTO_BACKUP_PREFIX)
            .substringBefore('.')
            .substringBefore('_')
            .toLongOrNull()
            ?: 0L

    // 可见性为 internal：存储信息（M6 / FR-8.7）需要复用同一个备份目录常量，避免两处拼路径漂移。
    internal companion object {
        /** meta.json 的生成端标识（PRD 7.3）。 */
        const val BACKUP_APP_ID: String = "coc-war-tool"

        /** 自动备份私有目录（相对 `filesDir`，PRD FR-8.3）。 */
        const val AUTO_BACKUP_DIRECTORY: String = "backups"

        const val AUTO_BACKUP_PREFIX: String = "pre_import_"

        /** 保留最近 5 份（PRD FR-8.3）。 */
        const val AUTO_BACKUP_KEEP: Int = 5
    }
}
