package com.cocwar.next.feature.roster.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.cloudImportErrorText

/**
 * 花名册云识别的弹层/覆盖层宿主（无状态，便于 Compose 测试）。
 *
 * - 隐私确认：上传前告知「几张截图 → 哪个服务商的哪个模型」，并说明会附带多少在册名字；
 * - 进度遮罩：准备/裁剪/上传期间阻止重复点击；
 * - 需要配置：无供应商 / 无 Key 时引导去设置；其他失败给一次普通错误提示。
 *
 * 错误文案复用 `feature/imports/cloud` 的 [cloudImportErrorText]（两条云通道同一套错误码）。
 */
@Composable
internal fun CloudRosterOverlays(
    state: CloudRosterImportUiState,
    onPrivacyConfirm: () -> Unit,
    onPrivacyCancel: () -> Unit,
    onOpenCloudSettings: () -> Unit,
    onErrorDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is CloudRosterImportUiState.Confirming -> CloudRosterPrivacyDialog(
            selection = state.selection,
            onConfirm = onPrivacyConfirm,
            onCancel = onPrivacyCancel,
            modifier = modifier,
        )

        is CloudRosterImportUiState.Preparing,
        CloudRosterImportUiState.Uploading,
        -> CloudRosterProgressOverlay(
            message = rosterCloudProgressText(state),
            modifier = modifier,
        )

        is CloudRosterImportUiState.Error -> if (state.error.needsSettings) {
            CloudRosterSettingsDialog(
                error = state.error,
                onOpenCloudSettings = onOpenCloudSettings,
                onDismiss = onErrorDismiss,
                modifier = modifier,
            )
        } else {
            CloudRosterErrorDialog(
                error = state.error,
                onDismiss = onErrorDismiss,
                modifier = modifier,
            )
        }

        CloudRosterImportUiState.Idle -> Unit
    }
}

/** 隐私确认：花名册截图同样会上传到用户配置的服务商，仅本次识别。 */
@Composable
private fun CloudRosterPrivacyDialog(
    selection: CloudRosterSelection,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val baseMessage = stringResource(
        R.string.roster_cloud_privacy_message,
        selection.uris.size,
        selection.profile.name,
        selection.profile.model,
    )
    val rosterNote = if (selection.promptSettings.includeRoster && selection.rosterNameCount > 0) {
        stringResource(R.string.imports_cloud_privacy_roster_note, selection.rosterNameCount)
    } else {
        null
    }
    ConfirmDialog(
        title = stringResource(R.string.roster_cloud_privacy_title),
        message = if (rosterNote == null) baseMessage else "$baseMessage\n\n$rosterNote",
        confirmLabel = stringResource(R.string.imports_cloud_privacy_confirm),
        dismissLabel = stringResource(R.string.roster_cancel),
        onConfirm = onConfirm,
        onDismiss = onCancel,
        modifier = modifier,
    )
}

/** 无配置 / 无 Key：明确引导设置，不发起必然失败的请求。 */
@Composable
private fun CloudRosterSettingsDialog(
    error: CloudImportError,
    onOpenCloudSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ConfirmDialog(
        title = stringResource(R.string.imports_cloud_settings_title),
        message = cloudImportErrorText(error),
        confirmLabel = stringResource(R.string.imports_cloud_settings_action),
        dismissLabel = stringResource(R.string.roster_cancel),
        onConfirm = onOpenCloudSettings,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

/** 其他失败（网络/鉴权/解析…）：只提示，不打断批量更新已有内容。 */
@Composable
private fun CloudRosterErrorDialog(
    error: CloudImportError,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(text = stringResource(R.string.roster_cloud_error_title)) },
        text = {
            Text(
                text = cloudImportErrorText(error),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.roster_cloud_ok))
            }
        },
    )
}

/** 整屏进度遮罩：阻止重复触发相册/预览；文案随阶段变化。 */
@Composable
private fun CloudRosterProgressOverlay(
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

/** 进度文案：复用战报云通道的阶段文案（同一条图片管线，阶段含义一致）。 */
@Composable
private fun rosterCloudProgressText(state: CloudRosterImportUiState): String = when (state) {
    is CloudRosterImportUiState.Preparing -> when (state.phase) {
        CloudImportPhase.DECODING -> stringResource(R.string.imports_cloud_progress_decoding)
        CloudImportPhase.CROPPING -> stringResource(R.string.imports_cloud_progress_cropping)
        CloudImportPhase.UPLOADING -> stringResource(R.string.imports_cloud_progress_uploading)
    }

    CloudRosterImportUiState.Uploading -> stringResource(R.string.imports_cloud_progress_uploading)
    else -> stringResource(R.string.imports_cloud_progress_decoding)
}
