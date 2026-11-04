package com.cocwar.next.feature.imports

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.R
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入页（PRD FR-1.1 五段式）：通道 → 解析 → 预览 → 确认 → 保存。
 *
 * 这一层只做 Android 接线：剪贴板、SAF 文件选择、提示词复制、导航回调；
 * 所有业务判断在 [ImportViewModel]，所有可见内容在无状态的 [ImportContent]。
 *
 * @param onNavigateBack 离开导入页（M1 导航由 Lead 在 app/ 层集成）
 * @param onImported 保存成功，回传新战报 id（跳详情/列表由调用方决定）
 */
@Composable
fun ImportScreen(
    onNavigateBack: () -> Unit,
    onImported: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ImportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ImportFileReader.read(context.contentResolver, uri)
            }
            when (result) {
                is ImportFileRead.Success -> viewModel.onFileLoaded(result.fileName, result.text)
                ImportFileRead.Failure -> viewModel.onFileLoadFailed()
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.imported.collect { eventId -> onImported(eventId) }
    }

    BackHandler(enabled = state is ImportUiState.Preview || state is ImportUiState.Saving) {
        if (state is ImportUiState.Preview) viewModel.onBackToInput()
    }

    ImportContent(
        state = state,
        prompt = prompt,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        onNavigateBack = onNavigateBack,
        onBackToInput = viewModel::onBackToInput,
        onCsvTextChange = viewModel::onCsvTextChange,
        onTypeSelected = viewModel::onTypeSelected,
        onParseClicked = viewModel::onParseClicked,
        onPasteClipboard = {
            val clipboardResult = runCatching { clipboard.getText()?.text }
            clipboardResult.fold(
                onSuccess = { text ->
                    if (text.isNullOrBlank()) viewModel.onClipboardEmpty() else viewModel.onClipboardLoaded(text)
                },
                onFailure = { viewModel.onClipboardUnavailable() },
            )
        },
        onChooseFile = {
            filePicker.launch(
                arrayOf(
                    "text/csv",
                    "text/plain",
                    "text/comma-separated-values",
                    "application/csv",
                ),
            )
        },
        onSave = viewModel::onRequestSave,
        onSelectSuggested = viewModel::onSelectSuggested,
        onSelectExistingMember = viewModel::onSelectExistingMember,
        onCreateNewMember = viewModel::onCreateNewMember,
        onFuzzyConfirmed = viewModel::onFuzzyConfirmed,
        onFuzzyCancelled = viewModel::onFuzzyCancelled,
        onLoadPrompt = viewModel::onLoadPrompt,
        onDismissPrompt = viewModel::onDismissPrompt,
        onDuplicateConfirmed = viewModel::onDuplicateConfirmed,
        onDuplicateCancelled = viewModel::onDuplicateCancelled,
        onCopyPrompt = { text ->
            clipboard.setText(AnnotatedString(text))
            scope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.imports_prompt_copied))
            }
        },
    )
}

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
            .padding(contentPadding)
        when (state) {
            is ImportUiState.Editing -> ImportInputPane(
                state = state,
                onTypeSelected = onTypeSelected,
                onCsvTextChange = onCsvTextChange,
                onParseClicked = onParseClicked,
                onPasteClipboard = onPasteClipboard,
                onChooseFile = onChooseFile,
                modifier = contentModifier,
            )

            is ImportUiState.Parsing -> ImportParsingPane(modifier = contentModifier)

            is ImportUiState.Preview -> ImportPreviewPane(
                type = state.type,
                data = state.data,
                saving = false,
                onTypeSelected = onTypeSelected,
                onSave = onSave,
                onBackToInput = onBackToInput,
                onEditIdentity = { rank -> editingRank = rank },
                modifier = contentModifier,
            )

            is ImportUiState.Saving -> ImportPreviewPane(
                type = state.type,
                data = state.data,
                saving = true,
                onTypeSelected = onTypeSelected,
                onSave = onSave,
                onBackToInput = onBackToInput,
                onEditIdentity = { rank -> editingRank = rank },
                modifier = contentModifier,
            )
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
    TopAppBar(
        title = {
            Text(
                text = stringResource(
                    if (state is ImportUiState.Preview || state is ImportUiState.Saving) {
                        R.string.imports_preview_title
                    } else {
                        R.string.imports_title
                    },
                ),
            )
        },
        navigationIcon = {
            IconButton(
                onClick = { if (isEditing) onNavigateBack() else onBackToInput() },
                enabled = state !is ImportUiState.Saving,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                )
            }
        },
        actions = {
            Box {
                TextButton(
                    onClick = { promptMenuOpen = true },
                    modifier = Modifier.heightIn(min = 48.dp),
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
