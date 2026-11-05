package com.cocwar.next.feature.backup

import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.datastore.BackupStateRepository
import com.cocwar.next.domain.backup.AutoBackupInfo
import com.cocwar.next.domain.backup.BackupAttackRow
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupEventConflict
import com.cocwar.next.domain.backup.BackupEventSummary
import com.cocwar.next.domain.backup.BackupExportResult
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.BackupMeta
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.backup.EventsCsvRow
import com.cocwar.next.domain.backup.MembersCsvRow
import com.cocwar.next.domain.backup.RosterCsvRow
import com.cocwar.next.domain.export.CsvExportAttack
import com.cocwar.next.domain.export.CsvExportEvent
import com.cocwar.next.domain.export.CsvExportMember
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.storage.StorageInfo
import com.cocwar.next.domain.storage.StorageInfoRepository
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** 测试用固定时间（epoch ms，东八区 2027-01-15 左右）。 */
internal const val BACKUP_NOW: Long = 1_800_000_000_000L

/**
 * 假备份仓库：只记录调用与返回测试安排的结果，不碰文件系统与数据库。
 *
 * 真实的两段式事务语义由 data 层测试覆盖；这里验证 UI 状态机与参数传递。
 */
internal class FakeBackupRepository(
    var localEventCount: Int = 3,
    var exportResult: BackupExportResult = BackupExportResult(
        eventCount = 3,
        memberRowCount = 120,
        rosterCount = 40,
        logicalHash = "hash-1",
        exportedAt = BACKUP_NOW,
    ),
    var exportFailure: Exception? = null,
    var parseOutcome: BackupParseOutcome = BackupParseOutcome.Success(sampleBackupContent()),
    var previewFailure: Exception? = null,
    var importResult: BackupImportResult = BackupImportResult(
        insertedEvents = 2,
        skippedSameEvents = 1,
        adoptedConflictEvents = 1,
        keptLocalConflictEvents = 0,
        createdMembers = 3,
        createdRosterEntries = 2,
        autoBackupFileName = "pre_import_1800000000000.zip",
    ),
    var importFailure: Exception? = null,
) : BackupRepository {

    var exportCalls: Int = 0
    var readCalls: Int = 0

    /** 「当前数据指纹」；用于备份提醒的 hash 比较。 */
    var currentHash: String = "hash-1"
    var hashCalls: Int = 0
    var previewCalls: Int = 0
    var importCalls: Int = 0

    var lastAppVersion: String? = null
    var lastClearExisting: Boolean = false

    val previewAdoptKeys: MutableList<Set<String>> = mutableListOf()
    val importAdoptKeys: MutableList<Set<String>> = mutableListOf()

    override suspend fun countLocalEvents(): Int = localEventCount

    override suspend fun exportBackup(output: OutputStream, appVersion: String): BackupExportResult {
        exportCalls++
        lastAppVersion = appVersion
        exportFailure?.let { throw it }
        output.write(byteArrayOf(0x50, 0x4B, 0x03, 0x04))
        return exportResult
    }

    override suspend fun readBackup(input: InputStream): BackupParseOutcome {
        readCalls++
        return parseOutcome
    }

    override suspend fun previewImport(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
    ): BackupImportPreview {
        previewCalls++
        previewAdoptKeys += adoptBackupEventKeys
        previewFailure?.let { throw it }
        return samplePreview()
    }

    override suspend fun importBackup(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
        clearExisting: Boolean,
    ): BackupImportResult {
        importCalls++
        importAdoptKeys += adoptBackupEventKeys
        lastClearExisting = clearExisting
        importFailure?.let { throw it }
        return importResult
    }

    override suspend fun autoBackupBeforeDangerousOperation(): AutoBackupInfo? = null

    override suspend fun currentLogicalHash(): String {
        hashCalls++
        return currentHash
    }
}

/** 一份最小可用的备份内容（1 场、1 名成员、1 条在册）。 */
internal fun sampleBackupContent(formatVersionWarning: String? = null): BackupContent = BackupContent(
    events = listOf(
        EventsCsvRow(
            eventKey = "event-1",
            eventName = "2026110401",
            type = WarType.WAR,
            round = 0,
            clanTotalStars = 87,
            clanTotalDestruction = "91.5%",
            isSample = false,
            createdAt = BACKUP_NOW,
        ),
    ),
    members = listOf(
        MembersCsvRow(
            eventKey = "event-1",
            rank = 1,
            playerName = "余味",
            role = Role.MEMBER,
            totalStars = 5,
            attack1 = BackupAttackRow(destruction = 100, opponentRank = 1, rawStars = 3),
            attack2 = BackupAttackRow(destruction = 80, opponentRank = 2, rawStars = 2),
            memberKey = "member-key-1",
            rawName = "余味",
            linkStatus = LinkStatus.CONFIRMED,
        ),
    ),
    roster = listOf(
        RosterCsvRow(
            nickname = "余味",
            role = Role.MEMBER,
            inRoster = true,
            joinedAt = BACKUP_NOW,
            memberKey = "member-key-1",
            sortOrder = 1024,
        ),
    ),
    meta = BackupMeta(
        formatVersion = 1,
        app = "coc-war-tool",
        appVersion = "0.2.0",
        exportedAt = BACKUP_NOW,
        logicalHash = "hash-1",
    ),
    formatVersionWarning = formatVersionWarning,
)

/** 默认预览：新增 2 / 相同 1 / 冲突 1 / 新成员 3 / 花名册新增 2。 */
internal fun samplePreview(): BackupImportPreview = BackupImportPreview(
    newEventCount = 2,
    sameEventCount = 1,
    conflicts = listOf(sampleConflict()),
    newMemberCount = 3,
    newRosterEntryCount = 2,
    warnings = listOf("备份 meta 计数与内容不一致，已按实际内容导入"),
)

/** 单个冲突场次 fixture。 */
internal fun sampleConflict(
    eventKey: String = "event-conflict",
    eventName: String = "2026110402",
): BackupEventConflict = BackupEventConflict(
    externalKey = eventKey,
    eventName = eventName,
    local = BackupEventSummary(
        type = WarType.WAR,
        createdAt = BACKUP_NOW,
        clanTotalStars = 80,
        memberCount = 40,
    ),
    backup = BackupEventSummary(
        type = WarType.WAR,
        createdAt = BACKUP_NOW + 86_400_000L,
        clanTotalStars = 87,
        memberCount = 41,
    ),
)

/** CSV 导出数据 fake：只记录调用与返回安排好的导出模型。 */
internal class FakeCsvExportRepository(
    var events: List<CsvExportEvent> = listOf(sampleCsvEvent()),
) : CsvExportRepository {

    var loadFailure: Exception? = null
    var loadAllCalls: Int = 0

    override suspend fun loadAllEvents(): List<CsvExportEvent> {
        loadAllCalls++
        loadFailure?.let { throw it }
        return events
    }

    override suspend fun loadEvent(eventId: String): CsvExportEvent? =
        events.firstOrNull { it.id == eventId }
}

/** 最小 CSV 导出 fixture：1 场、2 名成员（含空进攻槽与 -1）。 */
internal fun sampleCsvEvent(
    id: String = "csv-event-1",
    createdAt: Long = BACKUP_NOW,
): CsvExportEvent = CsvExportEvent(
    id = id,
    name = "2026110401",
    type = WarType.WAR,
    createdAt = createdAt,
    members = listOf(
        CsvExportMember(
            rank = 1,
            name = "余味",
            role = Role.LEADER,
            totalStars = 5,
            attacks = listOf(
                CsvExportAttack(destruction = 100, opponentRank = 1),
                CsvExportAttack(destruction = 80, opponentRank = 2),
            ),
        ),
        CsvExportMember(
            rank = 2,
            name = "阿丙",
            role = Role.MEMBER,
            totalStars = -1,
            attacks = listOf(CsvExportAttack(destruction = -1, opponentRank = null)),
        ),
    ),
)

/** 内存版存储占用（FR-8.7）；[failure] 非空时抛错，验证静默降级。 */
internal class FakeStorageInfoRepository(
    var info: StorageInfo = StorageInfo(
        databaseBytes = 2L * 1024 * 1024,
        backupBytes = 3L * 1024 * 1024,
        screenshotBytes = 4L * 1024 * 1024,
    ),
    var failure: Exception? = null,
) : StorageInfoRepository {

    var loadCalls: Int = 0
        private set

    override suspend fun load(): StorageInfo {
        loadCalls++
        failure?.let { throw it }
        return info
    }
}

/** 内存版「最近导出记录」：让 ViewModel 单测不依赖真实 DataStore 的异步写回。 */
internal class FakeBackupStateRepository(
    initial: BackupState = BackupState(lastExportAt = null, lastExportHash = null),
) : BackupStateRepository {

    private val mutable = MutableStateFlow(initial)

    override val state: Flow<BackupState> = mutable

    var recordCalls: Int = 0
        private set

    var lastRecorded: BackupState? = null
        private set

    override suspend fun recordExport(exportedAt: Long, logicalHash: String) {
        recordCalls++
        val recorded = BackupState(lastExportAt = exportedAt, lastExportHash = logicalHash)
        lastRecorded = recorded
        mutable.value = recorded
    }
}
