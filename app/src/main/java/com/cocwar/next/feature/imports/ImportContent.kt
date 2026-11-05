package com.cocwar.next.feature.imports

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.domain.model.WarType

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
    cloudBusy: Boolean = false,
    onCloudImport: () -> Unit = {},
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
                onCloudImport = onCloudImport,
                cloudBusy = cloudBusy,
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
