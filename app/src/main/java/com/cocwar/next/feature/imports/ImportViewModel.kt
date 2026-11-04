package com.cocwar.next.feature.imports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.imports.parse.CsvImportParser
import com.cocwar.next.domain.imports.ImportIssueSeverity
import com.cocwar.next.domain.imports.identity.ImportIdentityMatcher
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.identity.PlayerNameDisambiguator
import com.cocwar.next.domain.rule.imports.DuplicateImportDetector
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.repository.MemberRepository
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
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 导入页 ViewModel（PRD FR-1.1 / 1.2–1.10 / 9.1–9.3）。
 *
 * 职责只有三件事：
 * 1. 通道 → [CsvImportParser] 解析，失败不产出半份数据；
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
) : ViewModel() {

    /** 业务时间来源；单测可替换成固定时钟（时间口径见 PRD 6.10）。 */
    internal var clock: () -> Long = { System.currentTimeMillis() }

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

    /** 用户已确认「仍然新建」的重复候选事件 id；解析/切类型/返回输入态时清空。 */
    private var duplicateConfirmedEventId: String? = null

    /** 防重复触发查重协程（保存按钮可能被连点）。 */
    private var duplicateCheckRunning: Boolean = false

    private val commitRunner = ImportCommitRunner(
        warImportRepository = warImportRepository,
        scope = viewModelScope,
        publish = { newState -> _state.value = newState },
        onImported = { eventId ->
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
        startParse(current.csvText, current.type, previous = null)
    }

    /** 预览态「返回修改」：回到输入态，保留文本与类型。 */
    fun onBackToInput() {
        if (_state.value is ImportUiState.Saving) return
        duplicateConfirmedEventId = null
        _state.value = ImportUiState.Editing(type = _state.value.type, csvText = _state.value.csvText)
    }

    private fun startParse(text: String, type: WarType, previous: ImportPreviewData?) {
        duplicateConfirmedEventId = null
        duplicateCheckRunning = false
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
        val result = CsvImportParser.parse(text, type, createdAt)
        val draft = result.draft
        if (draft == null) {
            val messages = result.issues
                .filter { it.severity == ImportIssueSeverity.ERROR }
                .map { it.message }
            _state.value = ImportUiState.Editing(type, text, failure = ImportFailure.Parse(messages))
            return
        }

        val rawNames = draft.rows.map { it.rawName }
        val playerNames = PlayerNameDisambiguator.disambiguate(rawNames)
        val candidates = memberRepository.getIdentityCandidates()
        val matches = ImportIdentityMatcher.match(rawNames, candidates)
        val rows = ImportPreviewAssembler.buildRows(draft, playerNames, matches, previous)

        val month = MonthWindow.yearMonthOf(createdAt)
        val leagueCount = if (type == WarType.LEAGUE) {
            warImportRepository.countLeagueEventsInMonth(createdAt)
        } else {
            0
        }
        val existingNames = warEventRepository
            .observeEventsInMonth(month.year, month.month)
            .first()
            .map { it.name }

        duplicateConfirmedEventId = null
        _state.value = ImportUiState.Preview(
            type = type,
            csvText = text,
            data = ImportPreviewData(
                draft = draft,
                rows = rows,
                candidates = candidates,
                warnings = (draft.warnings + result.warnings.map { it.message }).distinct(),
                unclearCount = draft.unclearCellCount,
                leagueFull = type == WarType.LEAGUE && leagueCount >= WarNaming.LEAGUE_MAX_SEQUENCE,
                nextNameHint = ImportPreviewAssembler.nextNameHint(type, month, existingNames, leagueCount),
            ),
        )
    }

    // ------------------------------------------------------------------
    // 身份编辑（FR-1.5 / FR-1.10）
    // ------------------------------------------------------------------

    fun onSelectSuggested(rank: Int) {
        updateRow(rank) { row ->
            val suggestion = row.match.bestSuggestion ?: return@updateRow row
            row.copy(
                identity = RowIdentityChoice.UseExisting(
                    memberId = suggestion.memberId,
                    memberName = suggestion.canonicalName,
                    linkStatus = LinkStatus.CONFIRMED,
                ),
            )
        }
    }

    fun onSelectExistingMember(rank: Int, memberId: Long) {
        updatePreview { data ->
            val candidate = data.candidates.firstOrNull { it.memberId == memberId }
                ?: return@updatePreview data
            val usedByOtherRow = data.rows.any { other ->
                other.rank != rank &&
                    (other.identity as? RowIdentityChoice.UseExisting)?.memberId == memberId
            }
            if (usedByOtherRow) return@updatePreview data
            data.copy(
                rows = data.rows.map { row ->
                    if (row.rank == rank) {
                        row.copy(
                            identity = RowIdentityChoice.UseExisting(
                                memberId = candidate.memberId,
                                memberName = candidate.canonicalName,
                                linkStatus = LinkStatus.CONFIRMED,
                            ),
                        )
                    } else {
                        row
                    }
                },
                saveFailure = null,
            )
        }
    }

    fun onCreateNewMember(rank: Int, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updatePreview { data ->
            val duplicateOfOtherNew = data.rows.any { other ->
                other.rank != rank &&
                    (other.identity as? RowIdentityChoice.CreateNew)?.canonicalName == trimmed
            }
            if (duplicateOfOtherNew) return@updatePreview data
            data.copy(
                rows = data.rows.map { row ->
                    if (row.rank == rank) row.copy(identity = RowIdentityChoice.CreateNew(trimmed)) else row
                },
                saveFailure = null,
            )
        }
    }

    private fun updateRow(rank: Int, transform: (ImportRowUi) -> ImportRowUi) {
        updatePreview { data ->
            data.copy(
                rows = data.rows.map { if (it.rank == rank) transform(it) else it },
                saveFailure = null,
            )
        }
    }

    private fun updatePreview(transform: (ImportPreviewData) -> ImportPreviewData) {
        val current = _state.value as? ImportUiState.Preview ?: return
        _state.value = current.copy(data = transform(current.data))
    }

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
        if (current.data.duplicateWarning != null) return
        if (duplicateConfirmedEventId == null) {
            checkDuplicateBeforeSave(current)
            return
        }
        proceedSave(current)
    }

    /**
     * FR-1.7：保存前查一次「同类型 + 同东八区自然日 + 成员名重合 ≥80%」。
     * 查重失败不阻塞导入（宁可漏提示，也不能让用户无法保存）；用户确认后本场不再提示。
     */
    private fun checkDuplicateBeforeSave(current: ImportUiState.Preview) {
        if (duplicateCheckRunning) return
        duplicateCheckRunning = true
        viewModelScope.launch {
            val candidate = runCatching {
                val signatures = warEventRepository.findEventSignaturesOnDay(
                    type = current.type,
                    epochMillis = current.data.draft.createdAt,
                )
                DuplicateImportDetector.detect(
                    type = current.type,
                    createdAt = current.data.draft.createdAt,
                    memberRawNames = current.data.rows.map { it.rawName },
                    existing = signatures,
                )
            }.getOrNull()
            duplicateCheckRunning = false
            val latest = _state.value as? ImportUiState.Preview ?: return@launch
            if (candidate == null) {
                proceedSave(latest)
                return@launch
            }
            _state.value = latest.copy(
                data = latest.data.copy(
                    duplicateWarning = DuplicateWarningUi(
                        eventId = candidate.eventId,
                        eventName = WarNameFormatter.displayName(candidate.eventName),
                        overlapPercent = (candidate.overlap * 100).roundToInt(),
                    ),
                ),
            )
        }
    }

    /** 用户选择「仍然新建」：记录已确认的场次并继续原保存链路（含模糊确认）。 */
    fun onDuplicateConfirmed() {
        val current = _state.value as? ImportUiState.Preview ?: return
        val warning = current.data.duplicateWarning ?: return
        duplicateConfirmedEventId = warning.eventId
        val cleared = current.copy(data = current.data.copy(duplicateWarning = null))
        _state.value = cleared
        proceedSave(cleared)
    }

    /** 用户选择「取消」：留在预览态，不写库。 */
    fun onDuplicateCancelled() {
        val current = _state.value as? ImportUiState.Preview ?: return
        _state.value = current.copy(data = current.data.copy(duplicateWarning = null))
    }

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
        commitRunner.run(preview, preview.data)
    }

    // ------------------------------------------------------------------
    // 提示词（FR-1.9 / 9.1 / 9.2 / 9.3）
    // ------------------------------------------------------------------

    fun onLoadPrompt(kind: PromptKind) {
        promptController.load(kind)
    }

    fun onDismissPrompt() {
        promptController.dismiss()
    }

    private fun leagueFullFailure(createdAt: Long): ImportFailure.LeagueMonthFull {
        val month = MonthWindow.yearMonthOf(createdAt)
        return ImportFailure.LeagueMonthFull(month.year, month.month)
    }
}
