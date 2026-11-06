package com.cocwar.next.feature.backup

import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.SkippedEvent
import com.cocwar.next.domain.export.BackupReminder
import com.cocwar.next.domain.storage.StorageInfo

/**
 * 数据管理页状态（PRD FR-8.1 / 8.2 / 8.3 / 8.8）。
 *
 * 页面是一个明确的状态机：概览 → 导出中 / 读取中 → 导入预览 → 导入中 → 结果；
 * 读取失败进入 [BackupPage.Failure]，写入失败退回到预览并带上 [BackupPage.Preview.failure]
 * （本地数据未改变，用户可以重试或取消）。
 *
 * 文案不在这里拼：失败原因是 [BackupFailureReason]，界面层统一映射到
 * `strings_backup.xml`，因此 ViewModel 可以 100% 在 JVM 单测里断言。
 */
data class DataManagementUiState(
    val page: BackupPage,
    val lastExport: BackupState,
    val localEventCount: Int,
    /** 14 天备份提醒；null = 不显示黄条（无数据/未过期/hash 未变）。 */
    val reminder: BackupReminder? = null,
    /** 全量 CSV 导出进行中（防止重复点按）。 */
    val csvExportInProgress: Boolean = false,
    /** 本机占用（FR-8.7）；加载中/读取失败为 null，界面静默隐藏该区块。 */
    val storageInfo: StorageInfo? = null,
)

/** 数据管理页的页面态。 */
sealed interface BackupPage {

    /** 概览：备份说明 + 最近导出 + 导出/导入入口。 */
    data object Overview : BackupPage

    /**
     * 备份中存在异常场次，导入前先让用户确认（PRD 第 10 章）。
     *
     * 为什么单独一个状态：等到预览页才发现场次对不上就晚了，
     * 用户必须在**动数据之前**知道会少导入几场、为什么少。
     */
    data class SkipConfirm(val outcome: BackupParseOutcome.Success) : BackupPage {
        val total: Int get() = outcome.content.events.size + outcome.content.skippedEvents.size
        val kept: Int get() = outcome.content.events.size
        val skipped: List<SkippedEvent> get() = outcome.content.skippedEvents
    }

    /** 正在写 ZIP（SAF 输出流）。 */
    data object Exporting : BackupPage

    /** 正在读取并校验备份（不写库）。 */
    data object ImportParsing : BackupPage

    /**
     * 导入预览（两段式的第一段结果；本地数据未改变）。
     *
     * [adoptedKeys] 是用户勾选「采用备份」的冲突场次 `externalKey` 集合，默认空集 =
     * 全部冲突保留本机（PRD FR-8.2「不静默覆盖」）。
     */
    data class Preview(
        val content: BackupContent,
        val summary: BackupImportPreview,
        val adoptedKeys: Set<String>,
        /** readBackup 返回的防御式读取提示（缺列、meta 缺失等，不阻断）。 */
        val readWarnings: List<String>,
        /** meta.formatVersion 高于当前版本时的显著提示（PRD 7.3）。 */
        val formatVersionWarning: String?,
        val localEventCount: Int,
        /** 非空表示「清空后导入」二次确认弹层打开。 */
        val clearImport: ClearImportUi? = null,
        /** 写入失败：本地数据未改变，可就地重试。 */
        val failure: BackupFailure? = null,
    ) : BackupPage

    /** 正在写库（含导入前自动备份）。 */
    data object Importing : BackupPage

    /** 导入完成：写入统计 + 自动备份文件名（PRD FR-8.3）。 */
    data class Result(val result: BackupImportResult) : BackupPage

    /** 读取/校验失败：整页失败态，本地数据未改变。 */
    data class Failure(val failure: BackupFailure) : BackupPage
}

/** 「清空后导入」二次确认：必须原样输入 [CLEAR_CONFIRM_WORD] 才能确认。 */
data class ClearImportUi(
    /** 用户已输入的确认文字。 */
    val confirmText: String,
) {
    val isConfirmed: Boolean get() = confirmText.trim() == CLEAR_CONFIRM_WORD

    companion object {
        /** PRD FR-8.2：隐藏维护动作必须输入「清空」二次确认。 */
        const val CLEAR_CONFIRM_WORD: String = "清空"
    }
}

/**
 * 备份相关失败。
 *
 * [reason] 非空 = 读取/校验失败（映射到中文原因）；[message] 是数据层给的补充诊断，
 * 可能为空。写入失败（事务已回滚）也复用本类型，[reason] 为 null。
 */
data class BackupFailure(
    val reason: BackupFailureReason? = null,
    val message: String? = null,
)

/** 一次性 Snackbar 提示（导出结果；导入结果用整页 [BackupPage.Result] 呈现）。 */
sealed interface BackupUserMessage {

    data class Exported(val eventCount: Int) : BackupUserMessage

    data object ExportFailed : BackupUserMessage

    /** 全量 CSV 导出成功；[rowCount] 是数据行数（成员行，不含表头）。 */
    data class CsvExported(val rowCount: Int) : BackupUserMessage

    data object CsvExportFailed : BackupUserMessage
}
