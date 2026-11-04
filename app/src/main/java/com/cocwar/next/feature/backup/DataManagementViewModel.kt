package com.cocwar.next.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.datastore.BackupStateRepository
import com.cocwar.next.domain.backup.BackupFailureReason
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 数据管理 ViewModel（PRD FR-8.1 导出 / FR-8.2 导入两段式 / FR-8.3 自动备份 / FR-8.8 危险操作）。
 *
 * 边界职责：
 * - 本类不碰 `ContentResolver`：界面拿到 SAF 的 `Uri` 后，只把「打开输出/输入流」的
 *   回调传进来，方便 JVM 单测用内存流替身；
 * - 导入严格两段式：先 `readBackup`（失败不动本地数据）→ `previewImport`（只读）→
 *   用户确认后才 `importBackup`（一个事务）；「清空后导入」必须先输入「清空」。
 */
@HiltViewModel
class DataManagementViewModel @Inject constructor(
    private val backupRepository: BackupRepository,
    private val backupStateStore: BackupStateRepository,
) : ViewModel() {

    /** IO 调度器；单测替换成测试调度器，避免真实线程导致断言竞态。 */
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _page = MutableStateFlow<BackupPage>(BackupPage.Overview)
    val page: StateFlow<BackupPage> = _page.asStateFlow()

    /** 最近导出记录（时间 + 指纹）；来自 DataStore，换机/重装后重新开始（PRD 7.8）。 */
    val lastExport: StateFlow<BackupState> = backupStateStore.state.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = BackupState(lastExportAt = null, lastExportHash = null),
    )

    private val _localEventCount = MutableStateFlow(0)
    val localEventCount: StateFlow<Int> = _localEventCount.asStateFlow()

    private val _message = MutableStateFlow<BackupUserMessage?>(null)
    val message: StateFlow<BackupUserMessage?> = _message.asStateFlow()

    init {
        refreshLocalEventCount()
    }

    // ------------------------------------------------------------------
    // 导出（FR-8.1）
    // ------------------------------------------------------------------

    /**
     * 用户在 SAF 里选好保存位置后调用。
     *
     * @param openOutput 打开输出流（失败/取消返回 null）；由界面提供，本类负责关闭。
     * @param appVersion 写入 meta.json 的诊断版本号（BuildConfig.VERSION_NAME）。
     */
    fun onExportTargetReady(openOutput: () -> OutputStream?, appVersion: String) {
        if (_page.value is BackupPage.Exporting) return
        _page.value = BackupPage.Exporting
        viewModelScope.launch {
            val result = onIo {
                val output = openOutput() ?: error("无法写入所选位置")
                output.use { stream -> backupRepository.exportBackup(stream, appVersion) }
            }.getOrNull()
            if (result == null) {
                _page.value = BackupPage.Overview
                _message.value = BackupUserMessage.ExportFailed
                return@launch
            }
            // 文件已经写出去 → 先回到概览并提示，再记录指纹；
            // 记录失败不影响「导出成功」这个事实（下次导出会覆盖）。
            _page.value = BackupPage.Overview
            _message.value = BackupUserMessage.Exported(result.eventCount)
            onIo { backupStateStore.recordExport(result.exportedAt, result.logicalHash) }
        }
    }

    // ------------------------------------------------------------------
    // 导入：读取 + 预览（FR-8.2 第一段）
    // ------------------------------------------------------------------

    /** 用户在 SAF 里选好备份文件后调用；读取失败整页失败，本地数据不动。 */
    fun onImportFileReady(openInput: () -> InputStream?) {
        if (_page.value is BackupPage.ImportParsing) return
        _page.value = BackupPage.ImportParsing
        viewModelScope.launch {
            val outcome = onIo {
                val input = openInput() ?: error("无法读取所选文件")
                input.use { stream -> backupRepository.readBackup(stream) }
            }.getOrNull()
            when (outcome) {
                null -> _page.value = BackupPage.Failure(
                    BackupFailure(reason = BackupFailureReason.IO_ERROR, message = null),
                )

                is BackupParseOutcome.Failure -> _page.value = BackupPage.Failure(
                    BackupFailure(reason = outcome.reason, message = outcome.message),
                )

                is BackupParseOutcome.Success -> loadPreview(outcome)
            }
        }
    }

    private suspend fun loadPreview(outcome: BackupParseOutcome.Success) {
        val content = outcome.content
        val prepared = onIo {
            val summary = backupRepository.previewImport(content, emptySet())
            val localCount = backupRepository.countLocalEvents()
            summary to localCount
        }
        val (summary, localCount) = prepared.getOrElse { error ->
            _page.value = BackupPage.Failure(
                BackupFailure(reason = BackupFailureReason.IO_ERROR, message = error.message),
            )
            return
        }
        _localEventCount.value = localCount
        _page.value = BackupPage.Preview(
            content = content,
            summary = summary,
            adoptedKeys = emptySet(),
            readWarnings = outcome.warnings,
            formatVersionWarning = content.formatVersionWarning,
            localEventCount = localCount,
        )
    }

    /** 逐条切换「采用备份」（默认全部保留本机，PRD FR-8.2）。 */
    fun onToggleAdoptBackup(eventKey: String) {
        val current = _page.value as? BackupPage.Preview ?: return
        val keys = if (eventKey in current.adoptedKeys) {
            current.adoptedKeys - eventKey
        } else {
            current.adoptedKeys + eventKey
        }
        _page.value = current.copy(adoptedKeys = keys, failure = null)
        viewModelScope.launch {
            val refreshed = onIo {
                backupRepository.previewImport(current.content, keys)
            }.getOrNull() ?: return@launch
            val latest = _page.value as? BackupPage.Preview ?: return@launch
            if (latest.content === current.content && latest.adoptedKeys == keys) {
                _page.value = latest.copy(summary = refreshed)
            }
        }
    }

    // ------------------------------------------------------------------
    // 导入：写入（FR-8.2 第二段 / FR-8.3 / 8.8）
    // ------------------------------------------------------------------

    fun onConfirmImport() {
        val current = _page.value as? BackupPage.Preview ?: return
        startImport(current.copy(clearImport = null), clearExisting = false)
    }

    /** 「清空后导入」入口（隐藏维护动作，PRD FR-8.2）。 */
    fun onRequestClearImport() {
        val current = _page.value as? BackupPage.Preview ?: return
        _page.value = current.copy(clearImport = ClearImportUi(confirmText = ""))
    }

    fun onClearConfirmTextChange(text: String) {
        val current = _page.value as? BackupPage.Preview ?: return
        val dialog = current.clearImport ?: return
        _page.value = current.copy(clearImport = dialog.copy(confirmText = text))
    }

    fun onDismissClearImport() {
        val current = _page.value as? BackupPage.Preview ?: return
        _page.value = current.copy(clearImport = null)
    }

    /** 只有输入了「清空」才真正执行；否则什么都不做（PRD FR-8.2 / 8.8）。 */
    fun onConfirmClearImport() {
        val current = _page.value as? BackupPage.Preview ?: return
        val dialog = current.clearImport ?: return
        if (!dialog.isConfirmed) return
        startImport(current.copy(clearImport = null), clearExisting = true)
    }

    private fun startImport(preview: BackupPage.Preview, clearExisting: Boolean) {
        if (_page.value is BackupPage.Importing) return
        _page.value = BackupPage.Importing
        viewModelScope.launch {
            val outcome = onIo {
                backupRepository.importBackup(
                    content = preview.content,
                    adoptBackupEventKeys = preview.adoptedKeys,
                    clearExisting = clearExisting,
                )
            }
            outcome.fold(
                onSuccess = { result ->
                    refreshLocalEventCount()
                    _page.value = BackupPage.Result(result)
                },
                onFailure = { error ->
                    // 事务已回滚：退回预览，明确指出本地数据未改变，可重试。
                    _page.value = preview.copy(
                        failure = BackupFailure(reason = null, message = error.message),
                    )
                },
            )
        }
    }

    // ------------------------------------------------------------------
    // 导航与提示
    // ------------------------------------------------------------------

    /** 返回概览（结果页／失败页的「返回」，以及取消预览）。导入/导出进行中不允许跳出。 */
    fun onBackToOverview() {
        if (_page.value is BackupPage.Importing || _page.value is BackupPage.Exporting) return
        _page.value = BackupPage.Overview
        refreshLocalEventCount()
    }

    fun onMessageShown() {
        _message.value = null
    }

    private fun refreshLocalEventCount() {
        viewModelScope.launch {
            _localEventCount.value = try {
                backupRepository.countLocalEvents()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _localEventCount.value
            }
        }
    }

    /** 在 IO 调度器上执行并返回结果；取消异常必须继续上抛，不能被当成业务失败。 */
    private suspend fun <T> onIo(block: suspend () -> T): Result<T> = withContext(ioDispatcher) {
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
