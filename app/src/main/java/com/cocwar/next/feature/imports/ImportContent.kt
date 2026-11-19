package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.SegmentedModeSwitcher
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 无状态内容层：便于 Compose 渲染测试（只需喂一个 [ImportUiState]）。
 *
 * 身份编辑弹层与提示词弹层的开关属于纯界面状态，留在这一层，不污染 ViewModel。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportContent(
    state: ImportUiState,
    prompt: ImportPromptUi?,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onBackToInput: () -> Unit,
    onCsvTextChange: (String) -> Unit,
    onTypeSelected: (WarType) -> Unit,
    onParseClicked: () -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseFile: () -> Unit,
    onSave: () -> Unit,
    onSelectSuggested: (Int) -> Unit,
    onSelectExistingMember: (Int, Long) -> Unit,
    onCreateNewMember: (Int, String) -> Unit,
    onFuzzyConfirmed: (Map<Int, Boolean>) -> Unit,
    onFuzzyCancelled: () -> Unit,
    onLoadPrompt: (PromptKind) -> Unit,
    onDismissPrompt: () -> Unit,
    onCopyPrompt: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDuplicateConfirmed: () -> Unit = {},
    onDuplicateCancelled: () -> Unit = {},
    /** 相册兜底：图库没有截图时从系统相册选 1 张分享给外部 AI。 */
    onPickFromAlbum: () -> Unit = {},
    /** 截图模式当前选中的批次（spec 7.7.3）；CSV 模式为 null。 */
    screenshotBatch: ScreenshotBatchUi? = null,
    /** 选中的是不是最新一批，只影响材料卡标题措辞。 */
    isLatestBatch: Boolean = true,
    /** 换材料：打开整批选择器。 */
    onChangeBatch: () -> Unit = {},
    /** 主按钮：把当前批次（整批截图 + 提示词）分享给外部 AI。 */
    onShareBatch: () -> Unit = {},
    /** 外部 AI 回程接续条的张数（spec 7.7.7）；null 表示不显示。 */
    externalAiSharedCount: Int? = null,
    /** 导入模式（v2.4 §7.7.2）：截图 / CSV，记忆上次选择。 */
    importMode: ImportMode = ImportMode.CSV,
    onImportModeChange: (ImportMode) -> Unit = {},
    /** 截图批次全部导入过时的空态（阶段3B）；null = 没有截图或还有可用批次。 */
    materialEmpty: ScreenshotMaterialEmpty? = null,
    /** 在 App 内识别（v3.5 FR-7）：过程态；null = 空闲。 */
    recognition: RecognitionUi? = null,
    /** 识别主按钮：对当前选中批次发起云端 OCR。 */
    onRecognize: () -> Unit = {},
) {
    var editingRank by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            ImportTopBar(
                state = state,
                onNavigateBack = onNavigateBack,
                onBackToInput = onBackToInput,
                onLoadPrompt = onLoadPrompt,
            )
        },
    ) { contentPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            // 键盘弹出时把内容顶起（P1-1）：Scaffold 级唯一落点，不在子组件重复叠加。
            .imePadding()
            .padding(contentPadding)
        Column(modifier = contentModifier) {
            // 四个流程页共用同一条步骤指示，位置固定在内容区顶部（顶栏之下）。
            ImportStepTrail(
                state = state,
                modifier = Modifier.padding(
                    horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                    vertical = LocalSpacing.current.x2,
                ),
            )
            if (state is ImportUiState.Editing) {
                // 模式切换常驻页面顶部：它决定下面出现哪张材料卡。
                SegmentedModeSwitcher(
                    labels = listOf(
                        stringResource(R.string.imports_mode_screenshot),
                        stringResource(R.string.imports_mode_csv),
                    ),
                    selectedIndex = if (importMode == ImportMode.SCREENSHOT) 0 else 1,
                    onSelect = { index ->
                        onImportModeChange(if (index == 0) ImportMode.SCREENSHOT else ImportMode.CSV)
                    },
                    modifier = Modifier.padding(
                        horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                        vertical = LocalSpacing.current.x2,
                    ),
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                when (state) {
                    is ImportUiState.Editing -> ImportInputPane(
                        state = state,
                        mode = importMode,
                        onTypeSelected = onTypeSelected,
                        onCsvTextChange = onCsvTextChange,
                        onParseClicked = onParseClicked,
                        onPasteClipboard = onPasteClipboard,
                        onChooseFile = onChooseFile,
                        batch = screenshotBatch,
                        isLatestBatch = isLatestBatch,
                        onPickFromAlbum = onPickFromAlbum,
                        onChangeBatch = onChangeBatch,
                        onShareBatch = onShareBatch,
                        externalAiStrip = externalAiSharedCount,
                        materialEmpty = materialEmpty,
                        recognition = recognition,
                        onRecognize = onRecognize,
                        modifier = Modifier.fillMaxSize(),
                    )

                    is ImportUiState.Parsing -> ImportParsingPane(modifier = Modifier.fillMaxSize())

                    is ImportUiState.Preview -> ImportPreviewPane(
                        type = state.type,
                        data = state.data,
                        saving = false,
                        onTypeSelected = onTypeSelected,
                        onSave = onSave,
                        onBackToInput = onBackToInput,
                        onEditIdentity = { rank -> editingRank = rank },
                        modifier = Modifier.fillMaxSize(),
                    )

                    is ImportUiState.Saving -> ImportPreviewPane(
                        type = state.type,
                        data = state.data,
                        saving = true,
                        onTypeSelected = onTypeSelected,
                        onSave = onSave,
                        onBackToInput = onBackToInput,
                        onEditIdentity = { rank -> editingRank = rank },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        val preview = state as? ImportUiState.Preview
        if (preview != null && editingRank != 0) {
            val row = preview.data.rows.firstOrNull { it.rank == editingRank }
            if (row != null) {
                IdentityEditorSheet(
                    row = row,
                    candidates = preview.data.candidates,
                    takenMemberIds = takenMemberIds(preview.data, editingRank),
                    takenNewNames = takenNewNames(preview.data, editingRank),
                    onDismiss = { editingRank = 0 },
                    onSelectSuggested = onSelectSuggested,
                    onSelectExistingMember = onSelectExistingMember,
                    onCreateNewMember = onCreateNewMember,
                )
            }
        }

        val fuzzy = preview?.data?.fuzzyConfirm
        if (fuzzy != null) {
            FuzzyConfirmDialog(
                confirm = fuzzy,
                onConfirm = onFuzzyConfirmed,
                onCancel = onFuzzyCancelled,
            )
        }

        val duplicate = preview?.data?.duplicateWarning
        if (duplicate != null) {
            ConfirmDialog(
                title = stringResource(R.string.imports_duplicate_title),
                message = stringResource(
                    R.string.imports_duplicate_message,
                    duplicate.eventName,
                    duplicate.overlapPercent,
                ),
                confirmLabel = stringResource(R.string.imports_duplicate_keep_new),
                dismissLabel = stringResource(R.string.imports_duplicate_cancel),
                onConfirm = onDuplicateConfirmed,
                onDismiss = onDuplicateCancelled,
            )
        }

        if (prompt != null) {
            PromptDialog(
                prompt = prompt,
                onSwitchKind = onLoadPrompt,
                onCopy = { onCopyPrompt(prompt.text) },
                onDismiss = onDismissPrompt,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImportTopBar(
    state: ImportUiState,
    onNavigateBack: () -> Unit,
    onBackToInput: () -> Unit,
    onLoadPrompt: (PromptKind) -> Unit,
) {
    var promptMenuOpen by remember { mutableStateOf(false) }
    val isEditing = state is ImportUiState.Editing
    AppTopBar(
        title = stringResource(
            if (state is ImportUiState.Preview || state is ImportUiState.Saving) {
                R.string.imports_preview_title
            } else {
                R.string.imports_title
            },
        ),
        onNavigateBack = { if (isEditing) onNavigateBack() else onBackToInput() },
        backContentDescription = stringResource(R.string.nav_back),
        backEnabled = state !is ImportUiState.Saving,
        actions = {
            Box {
                TextButton(
                    onClick = { promptMenuOpen = true },
                    modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                ) {
                    Text(text = stringResource(R.string.imports_prompt_action))
                }
                DropdownMenu(
                    expanded = promptMenuOpen,
                    onDismissRequest = { promptMenuOpen = false },
                ) {
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.imports_prompt_war)) },
                        onClick = {
                            promptMenuOpen = false
                            onLoadPrompt(PromptKind.WAR_REPORT)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = stringResource(R.string.imports_prompt_roster)) },
                        onClick = {
                            promptMenuOpen = false
                            onLoadPrompt(PromptKind.ROSTER)
                        },
                    )
                }
            }
        },
    )
}

private fun takenMemberIds(data: ImportPreviewData, editingRank: Int): Set<Long> =
    data.rows
        .filter { it.rank != editingRank }
        .mapNotNull { (it.identity as? RowIdentityChoice.UseExisting)?.memberId }
        .toSet()

private fun takenNewNames(data: ImportPreviewData, editingRank: Int): Set<String> =
    data.rows
        .filter { it.rank != editingRank }
        .mapNotNull { (it.identity as? RowIdentityChoice.CreateNew)?.canonicalName }
        .toSet()
