package com.cocwar.next.feature.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.imports.parse.CsvImportParser
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarImportRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 导入页 ViewModel（PRD FR-1.1 / 1.2–1.10 / 9.1–9.3）。
 *
 * 职责只有三件事：
 * 1. 通道 → [CsvImportParser][ImportPreviewBuilder] 解析，失败不产出半份数据；
 * 2. 解析成功 → 消歧 + 身份匹配（三档闸门）+ 默认选择；
 * 3. 保存 → 折叠成 [com.cocwar.next.domain.imports.ImportCommitRequest]，
 *    交给 [WarImportRepository.commitImport] 一次事务落库（按钮防重）。
 *
 * 不碰 DAO、不造数据、不拼 UI 文案（失败一律是 [ImportFailure] 类型）。
 */
@HiltViewModel
class ImportViewModel @Inject constructor(
    private val memberRepository: MemberRepository,
    private val rosterRepository: RosterRepository,
    private val warEventRepository: WarEventRepository,
    private val warImportRepository: WarImportRepository,
    private val settingsDataStore: SettingsDataStore,
    private val traceRepository: RecognitionTraceRepository,
) : ViewModel() {

    /** 业务时间来源；单测可替换成固定时钟（时间口径见 PRD 6.10）。 */
    internal var clock: () -> Long = { System.currentTimeMillis() }

    /**
     * 导入模式（v2.4）：记住上次选择，默认 CSV。
     *
     * 模式只影响「CSV 从哪来」，解析/预览/保存完全共用一条链路。
     */
    private val _importMode = MutableStateFlow(ImportMode.CSV)
    val importMode: StateFlow<ImportMode> = _importMode.asStateFlow()

    /** 模式是否已被调用方强制指定（FR-11.7 通知进入）；此时不再让持久化偏好覆盖。 */
    private var importModeForced = false

    init {
        viewModelScope.launch {
            settingsDataStore.importMode.first()?.let { wire ->
                if (!importModeForced) _importMode.value = ImportMode.fromWireValue(wire)
            }
        }
    }

    /** 切模式并记忆；不改动已粘贴的 CSV，也不触发重新解析。 */
    fun setImportMode(mode: ImportMode) {
        if (_importMode.value == mode) return
        _importMode.value = mode
        viewModelScope.launch { settingsDataStore.setImportMode(mode.wireValue) }
    }

    /**
     * 临时切换模式但**不写偏好**（PRD FR-11.7：从截屏完成通知进来）。
     *
     * 与 [setImportMode] 只差一点：不落 DataStore，用户上次选的模式保持不变。
     * 同时锁住本 ViewModel，避免构造时刚发起的「读偏好」协程随后把模式覆盖回去。
     */
    fun forceImportMode(mode: ImportMode) {
        importModeForced = true
        _importMode.value = mode
    }

    /** 选中 / 清除当前截图批次（阶段3B）：保存时作为 `sourceBatchId` 写入。 */
    fun onSourceBatchSelected(groupId: String?) = batchController.select(groupId)

    /** 图库或导入结果变化后刷新「已导入」清单（选择器与材料卡都读它）。 */
    fun refreshImportedBatches() = batchController.refresh()

    private val _state = MutableStateFlow<ImportUiState>(ImportUiState.Editing(type = WarType.WAR))
    val state: StateFlow<ImportUiState> = _state.asStateFlow()

    private val _imported = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val imported: SharedFlow<String> = _imported.asSharedFlow()

    private val promptController = ImportPromptController(
        rosterRepository = rosterRepository,
        scope = viewModelScope,
        currentType = { _state.value.type },
    )
    val prompt: StateFlow<ImportPromptUi?> = promptController.state

    /** 解析 + 消歧 + 身份匹配 + 预览装配；只读，不写库。 */
    private val previewBuilder = ImportPreviewBuilder(
        memberRepository = memberRepository,
        warEventRepository = warEventRepository,
        warImportRepository = warImportRepository,
    )

    /** FR-1.7 查重协作者：持有确认状态，保存链路只与它交互。 */
    private val duplicateGuard = ImportDuplicateGuard(
        warEventRepository = warEventRepository,
        scope = viewModelScope,
        preview = { _state.value as? ImportUiState.Preview },
        publish = { _state.value = it },
        proceed = { proceedSave(it) },
    )

    /** 阶段3B：截图批次（选中项 → 保存时写 `source_batch_id`；已导入清单 → 选择器禁用）。 */
    private val batchController = ImportBatchController(
        warEventRepository = warEventRepository,
        scope = viewModelScope,
    )

    /** 批次 id → 已导入那场的「第 N 场」；界面据此禁用已导入批次并显示「已导入 · 第 N 场」。 */
    val importedBatches: StateFlow<Map<String, Int>> = batchController.importedBatches

    /** 当前批次来源；保存时写进 `source_batch_id`（导入成功后自动清空，阶段3B）。 */
    val selectedBatchId: StateFlow<String?> = batchController.selectedBatchId

    private val commitRunner = ImportCommitRunner(
        warImportRepository = warImportRepository,
        scope = viewModelScope,
        publish = { newState -> _state.value = newState },
        onImported = { eventId ->
            // PRD FR-7.7：把溯源图绑到刚落库的这场战报；绑定失败不影响保存结果。
            val batchId = selectedBatchId.value
            if (batchId != null) {
                viewModelScope.launch {
                    runCatching { traceRepository.bindEvent(batchId, eventId) }
                }
            }
            batchController.onImportSucceeded()
            _imported.tryEmit(eventId)
        },
    )

    // ------------------------------------------------------------------
    // 通道：文本 / 剪贴板 / 文件
    // ------------------------------------------------------------------

    fun onCsvTextChange(text: String) {
        val current = _state.value as? ImportUiState.Editing ?: return
        _state.value = current.copy(csvText = text, notice = null, failure = null)
    }

    fun onClipboardLoaded(text: String) {
        // 手工来源不带批次：避免把「别的截图批次」错记到这场战报上（阶段3B）。
        batchController.select(null)
        val current = _state.value
        _state.value = ImportUiState.Editing(
            type = current.type,
            csvText = text,
            notice = ImportNotice.ClipboardLoaded,
        )
    }

    fun onClipboardEmpty() {
        _state.value = ImportUiState.Editing(
            type = _state.value.type,
            csvText = _state.value.csvText,
            failure = ImportFailure.ClipboardEmpty,
        )
    }

    fun onClipboardUnavailable() {
        _state.value = ImportUiState.Editing(
            type = _state.value.type,
            csvText = _state.value.csvText,
            failure = ImportFailure.ClipboardUnavailable,
        )
    }

    fun onFileLoaded(fileName: String, content: String) {
        batchController.select(null)
        _state.value = ImportUiState.Editing(
            type = _state.value.type,
            csvText = content,
            notice = ImportNotice.FileLoaded(fileName),
        )
    }

    fun onFileLoadFailed() {
        _state.value = ImportUiState.Editing(
            type = _state.value.type,
            csvText = _state.value.csvText,
            failure = ImportFailure.FileRead,
        )
    }

    /**
     * 在 App 内识别的完成回执（v3.5 FR-7）：成功 → CSV 文本填进输入框并切回
     * CSV 模式（与分享回程同构，解析/预览/保存全部复用既有链路）；
     * 失败不经过这里——协作者在自己的状态里就地展示。
     */
    fun onRecognitionFinished(outcome: RecognitionOutcome) {
        val csv = (outcome as? RecognitionOutcome.Success)?.csvText ?: return
        _state.value = ImportUiState.Editing(
            type = _state.value.type,
            csvText = csv,
            notice = ImportNotice.Recognized,
        )
        setImportMode(ImportMode.CSV)
    }

    // ------------------------------------------------------------------
    // 解析与类型切换（FR-1.8）
    // ------------------------------------------------------------------

    fun onTypeSelected(type: WarType) {
        when (val current = _state.value) {
            is ImportUiState.Saving -> Unit
            is ImportUiState.Parsing -> Unit
            is ImportUiState.Editing -> {
                if (current.type != type) {
                    _state.value = current.copy(type = type, failure = null)
                }
            }
            is ImportUiState.Preview -> {
                if (current.type != type) {
                    startParse(current.csvText, type, previous = current.data)
                }
            }
        }
    }

    fun onParseClicked() {
        val current = _state.value as? ImportUiState.Editing ?: return
        startParse(current.csvText, CsvImportParser.detectType(current.csvText, current.type), previous = null)
    }

    /** 预览态「返回修改」：回到输入态，保留文本与类型。 */
    fun onBackToInput() {
        if (_state.value is ImportUiState.Saving) return
        duplicateGuard.reset()
        _state.value = ImportUiState.Editing(type = _state.value.type, csvText = _state.value.csvText)
    }

    private fun startParse(text: String, type: WarType, previous: ImportPreviewData?) {
        duplicateGuard.reset()
        if (text.isBlank()) {
            _state.value = ImportUiState.Editing(type, text, failure = ImportFailure.EmptyInput)
            return
        }
        _state.value = ImportUiState.Parsing(type, text)
        viewModelScope.launch {
            try {
                parseAndBuildPreview(text, type, previous)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = ImportUiState.Editing(
                    type = type,
                    csvText = text,
                    failure = ImportFailure.Parse(listOfNotNull(e.message)),
                )
            }
        }
    }

    private suspend fun parseAndBuildPreview(text: String, type: WarType, previous: ImportPreviewData?) {
        val createdAt = previous?.draft?.createdAt ?: clock()
        when (val outcome = previewBuilder.build(text, type, previous, createdAt)) {
            is ImportPreviewBuilder.Outcome.Failed ->
                _state.value = ImportUiState.Editing(type, text, failure = ImportFailure.Parse(outcome.messages))

            is ImportPreviewBuilder.Outcome.Ready -> {
                duplicateGuard.reset()
                _state.value = ImportUiState.Preview(type = type, csvText = text, data = outcome.data)
            }
        }
    }

    // ------------------------------------------------------------------
    // 身份编辑（FR-1.5 / FR-1.10）
    // ------------------------------------------------------------------

    /** 身份编辑的实际变换在 [ImportIdentityEditor]；这里只做转接，保持对界面稳定的 API。 */
    private val identityEditor = ImportIdentityEditor(
        state = { _state.value },
        publish = { _state.value = it },
    )

    fun onSelectSuggested(rank: Int) = identityEditor.selectSuggested(rank)

    fun onSelectExistingMember(rank: Int, memberId: Long) =
        identityEditor.selectExistingMember(rank, memberId)

    fun onCreateNewMember(rank: Int, name: String) = identityEditor.createNewMember(rank, name)

    // ------------------------------------------------------------------
    // 保存与确认（FR-1.4 / FR-1.5 / FR-1.6）
    // ------------------------------------------------------------------

    fun onRequestSave() {
        val current = _state.value as? ImportUiState.Preview ?: return
        if (current.data.leagueFull) {
            _state.value = current.copy(
                data = current.data.copy(saveFailure = leagueFullFailure(current.data.draft.createdAt)),
            )
            return
        }
        duplicateGuard.requestSave(current)
    }

    /** 用户选择「仍然新建」。 */
    fun onDuplicateConfirmed() = duplicateGuard.confirm()

    /** 用户选择「取消」。 */
    fun onDuplicateCancelled() = duplicateGuard.cancel()

    /** 没有重复导入阻断时的原保存链路（联赛满员 → 模糊确认 → 提交）。 */
    private fun proceedSave(current: ImportUiState.Preview) {
        val fuzzyRows = ImportRequestBuilder.fuzzyConfirmRows(current.data)
        if (fuzzyRows.isNotEmpty()) {
            _state.value = current.copy(
                data = current.data.copy(
                    fuzzyConfirm = FuzzyConfirmUi(
                        fuzzyRows.map { row ->
                            FuzzyConfirmRowUi(
                                rank = row.rank,
                                rawName = row.rawName,
                                playerName = row.playerName,
                                suggestionName = row.match.bestSuggestion?.canonicalName ?: row.playerName,
                                suggestionMemberId = row.match.bestSuggestion?.memberId ?: 0L,
                            )
                        },
                    ),
                ),
            )
            return
        }
        commit(preview = current)
    }

    /** 逐条确认结果：`true` = 同一人并入建议，`false` = 保留新成员（默认）。 */
    fun onFuzzyConfirmed(decisions: Map<Int, Boolean>) {
        val current = _state.value as? ImportUiState.Preview ?: return
        if (current.data.fuzzyConfirm == null) return
        val rows = current.data.rows.map { row ->
            val suggestion = row.match.bestSuggestion
            if (decisions[row.rank] == true && suggestion != null) {
                row.copy(
                    identity = RowIdentityChoice.UseExisting(
                        memberId = suggestion.memberId,
                        memberName = suggestion.canonicalName,
                        linkStatus = LinkStatus.CONFIRMED,
                    ),
                )
            } else {
                row
            }
        }
        commit(preview = current.copy(data = current.data.copy(rows = rows, fuzzyConfirm = null)))
    }

    fun onFuzzyCancelled() {
        val current = _state.value as? ImportUiState.Preview ?: return
        _state.value = current.copy(data = current.data.copy(fuzzyConfirm = null))
    }

    private fun commit(preview: ImportUiState.Preview) {
        commitRunner.run(preview, preview.data, batchController.selectedBatchId.value)
    }

    /** 提示词（FR-1.9 / 9.1–9.3）：加载与关闭都委托给控制器。 */
    fun onLoadPrompt(kind: PromptKind) = promptController.load(kind)

    fun onDismissPrompt() = promptController.dismiss()

    /**
     * 取战报/花名册提示词文本（不弹层），供「分享截图给外部 AI」自动注入。
     *
     * 名单读取失败时返回 null：分享仍然继续，只是不带提示词，不阻断主流程。
     */
    suspend fun buildPromptText(kind: PromptKind): String? =
        runCatching { promptController.text(kind) }.getOrNull()

    private fun leagueFullFailure(createdAt: Long): ImportFailure.LeagueMonthFull {
        val month = MonthWindow.yearMonthOf(createdAt)
        return ImportFailure.LeagueMonthFull(month.year, month.month)
    }

}