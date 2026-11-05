package com.cocwar.next.feature.imports.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 云端截图通道的弹层/覆盖层宿主（无状态，便于 Compose 测试）。
 *
 * 三种形态：
 * - 隐私确认：上传前明确告知「哪些截图会发给哪个服务商的哪个模型」；
 * - 进度覆盖层：准备/裁剪/上传期间整屏遮罩，防止重复点击与误操作；
 * - 需要配置：无供应商 / 无 Key 时引导去「云端 OCR 设置」，不偷偷调用。
 *
 * 普通失败（网络/鉴权/解析）由页面用 Snackbar 提示，不在这里弹窗打断。
 */
@Composable
internal fun CloudImportOverlays(
    state: CloudImportUiState,
    onPrivacyConfirm: () -> Unit,
    onPrivacyCancel: () -> Unit,
    onOpenCloudSettings: () -> Unit,
    onErrorDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is CloudImportUiState.Confirming -> CloudPrivacyDialog(
            selection = state.selection,
            onConfirm = onPrivacyConfirm,
            onCancel = onPrivacyCancel,
            modifier = modifier,
        )

        is CloudImportUiState.Preparing, CloudImportUiState.Uploading -> CloudProgressOverlay(
            message = cloudImportProgressText(state),
            modifier = modifier,
        )

        is CloudImportUiState.Error -> if (state.error.needsSettings) {
            CloudSettingsRequiredDialog(
                error = state.error,
                onOpenCloudSettings = onOpenCloudSettings,
                onDismiss = onErrorDismiss,
                modifier = modifier,
            )
        }

        CloudImportUiState.Idle -> Unit
    }
}

/** 隐私确认（PRD M4：上传前必须让用户知道截图会发给谁）。 */
@Composable
private fun CloudPrivacyDialog(
    selection: CloudPendingSelection,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val imageCount = selection.uris.size
    val providerName = selection.profile.name
    val modelName = selection.profile.model
    val baseMessage = stringResource(
        R.string.imports_cloud_privacy_message,
        imageCount,
        providerName,
        modelName,
    )
    val rosterNote = if (selection.promptSettings.includeRoster && selection.rosterNameCount > 0) {
        stringResource(R.string.imports_cloud_privacy_roster_note, selection.rosterNameCount)
    } else {
        null
    }
    ConfirmDialog(
        title = stringResource(R.string.imports_cloud_privacy_title),
        message = if (rosterNote == null) baseMessage else "$baseMessage\n\n$rosterNote",
        confirmLabel = stringResource(R.string.imports_cloud_privacy_confirm),
        dismissLabel = stringResource(R.string.imports_cloud_privacy_cancel),
        onConfirm = onConfirm,
        onDismiss = onCancel,
        modifier = modifier,
    )
}

/** 无配置 / 无 Key：明确引导设置，而不是发一个必然失败的请求。 */
@Composable
private fun CloudSettingsRequiredDialog(
    error: CloudImportError,
    onOpenCloudSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ConfirmDialog(
        title = stringResource(R.string.imports_cloud_settings_title),
        message = cloudImportErrorText(error),
        confirmLabel = stringResource(R.string.imports_cloud_settings_action),
        dismissLabel = stringResource(R.string.imports_cloud_cancel),
        onConfirm = onOpenCloudSettings,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

/** 整屏进度遮罩：阻止重复触发相册/按钮；文案随阶段变化。 */
@Composable
private fun CloudProgressOverlay(
    message: String,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f),
        onClick = {},
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = shapes.cardEmphasis,
            ) {
                Column(
                    modifier = Modifier.padding(
                        horizontal = spacing.x6,
                        vertical = spacing.x5,
                    ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(spacing.x2),
                ) {
                    LoadingState(message = message)
                }
            }
        }
    }
}
