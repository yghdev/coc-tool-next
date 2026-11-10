package com.cocwar.next.feature.cloudsettings

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 云端 OCR 设置页（M4）。
 *
 * ViewModel 只注入 [com.cocwar.next.domain.cloud.CloudOcrService]（内部解密 Key），
 * 本页不读取/不展示 API Key 明文；所有操作失败提示都不包含 Key。
 *
 * @param onNavigateBack 返回上一页
 */
@Composable
fun CloudOcrSettingsScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CloudOcrSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is CloudSettingsUiEvent.Message ->
                    snackbarHostState.showSnackbar(event.message.resolve(context))
            }
        }
    }

    CloudSettingsContent(
        state = state,
        actions = CloudSettingsActions(
            onNavigateBack = onNavigateBack,
            onRetry = viewModel::retry,
            onStartCreate = viewModel::startCreate,
            onStartEdit = viewModel::startEdit,
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onDismissDelete = viewModel::dismissDeleteDialog,
            onSetActive = viewModel::setActiveProfile,
            onDismissEditor = viewModel::dismissEditor,
            onNameChange = viewModel::onNameChange,
            onProtocolChange = viewModel::onProtocolChange,
            onBaseUrlChange = viewModel::onBaseUrlChange,
            onModelChange = viewModel::onModelChange,
            onApiKeyInputChange = viewModel::onApiKeyInputChange,
            onFetchModels = viewModel::fetchModels,
            onProbe = viewModel::probe,
            onSelectEffort = viewModel::selectEffort,
            onSelectCustomEffort = viewModel::selectCustomEffort,
            onCustomEffortChange = viewModel::onCustomEffortChange,
            onMaxTokensChange = viewModel::onMaxTokensChange,
            onTemperatureChange = viewModel::onTemperatureChange,
            onImageMaxSideChange = viewModel::onImageMaxSideChange,
            onImageQualityChange = viewModel::onImageQualityChange,
            onSaveProfile = viewModel::saveProfile,
            onWarPromptChange = viewModel::onWarPromptChange,
            onRosterPromptChange = viewModel::onRosterPromptChange,
            onIncludeRosterChange = viewModel::onIncludeRosterChange,
            onAppendOutputContractChange = viewModel::onAppendOutputContractChange,
            onAutoCropChange = viewModel::onAutoCropChange,
            onRestoreDefaultPrompts = viewModel::restoreDefaultPrompts,
            onSavePrompts = viewModel::savePrompts,
        ),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** 无状态内容层：便于编辑页/空态/浅深色的 Compose 渲染测试。 */
@Composable
internal fun CloudSettingsContent(
    state: CloudSettingsUiState,
    actions: CloudSettingsActions,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            // 提示词编辑聚焦时整页顶起（P1-1）。
            .imePadding(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.cloud_settings_title),
                onNavigateBack = actions.onNavigateBack,
                backContentDescription = stringResource(R.string.cloud_settings_back),
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        when (state) {
            CloudSettingsUiState.Loading -> CloudStateContainer(contentPadding) {
                LoadingState(message = stringResource(R.string.cloud_settings_loading))
            }

            is CloudSettingsUiState.Failed -> CloudStateContainer(contentPadding) {
                ErrorState(
                    message = stringResource(R.string.cloud_settings_error),
                    retryLabel = stringResource(R.string.cloud_settings_retry),
                    onRetry = actions.onRetry,
                )
            }

            is CloudSettingsUiState.Content -> {
                val editor = state.editor
                if (editor != null) {
                    CloudProfileEditorPage(
                        content = state,
                        editor = editor,
                        actions = actions,
                        modifier = Modifier.padding(contentPadding),
                    )
                } else {
                    CloudSettingsOverview(
                        content = state,
                        actions = actions,
                        modifier = Modifier.padding(contentPadding),
                    )
                }
            }
        }
    }

    val content = state as? CloudSettingsUiState.Content
    val deleteTarget = content?.deleteConfirm
    if (deleteTarget != null) {
        ConfirmDialog(
            title = stringResource(R.string.cloud_delete_title),
            message = stringResource(R.string.cloud_delete_message, deleteTarget.name),
            confirmLabel = stringResource(R.string.cloud_delete_confirm),
            onConfirm = actions.onConfirmDelete,
            onDismiss = actions.onDismissDelete,
            dismissLabel = stringResource(R.string.cloud_dialog_cancel),
            destructive = true,
        )
    }
}

@Composable
private fun CloudStateContainer(
    contentPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    val spacing = LocalSpacing.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = spacing.x6, vertical = spacing.x4),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 消息映射：ViewModel 只产出类型，中文集中在 strings_cloudsettings.xml。 */
internal fun CloudSettingsMessage.resolve(context: Context): String = when (this) {
    is CloudSettingsMessage.ProfileSaved ->
        context.getString(R.string.cloud_snackbar_profile_saved, name)
    is CloudSettingsMessage.ProfileDeleted ->
        context.getString(R.string.cloud_snackbar_profile_deleted, name)
    CloudSettingsMessage.PromptSaved -> context.getString(R.string.cloud_snackbar_prompts_saved)
    CloudSettingsMessage.ApiKeyRequired -> context.getString(R.string.cloud_snackbar_api_key_required)
    CloudSettingsMessage.FormInvalid -> context.getString(R.string.cloud_snackbar_form_invalid)
    CloudSettingsMessage.PromptBlank -> context.getString(R.string.cloud_snackbar_prompt_blank)
    is CloudSettingsMessage.OperationFailed -> detail
        ?.takeIf { it.isNotBlank() }
        ?.let { context.getString(R.string.cloud_snackbar_operation_failed, it) }
        ?: context.getString(R.string.cloud_snackbar_operation_failed_generic)
}
