package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.feature.roster.cloud.CloudRosterCaptureSection
import com.cocwar.next.feature.roster.cloud.CloudRosterImportUiState
import com.cocwar.next.feature.roster.cloud.CloudRosterOverlays

/**
 * 批量更新全屏弹层（PRD FR-6.8 / 6.9）：
 * 粘贴名单（或从截图云端识别）→ 解析 → 四类差异预览 → 应用。
 *
 * 云端截图只是「另一种输入方式」：识别结果仍然写进同一个输入框，
 * 走 `onTextChange + onPreview` 的既有四类差异预览，不新造保存链路。
 *
 * @param cloudState 云识别状态；Idle 时弹层不可见，不影响原有粘贴流程
 * @param onCloudPick 相册多选入口（由 RosterScreen 接线 SAF）
 * @param onOpenCloudSettings 去云端 OCR 设置；默认空实现，导航由 app/ 层注入
 */
@Composable
internal fun RosterBatchUpdateDialog(
    state: RosterBatchUpdateState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit,
    cloudState: CloudRosterImportUiState = CloudRosterImportUiState.Idle,
    onCloudPick: () -> Unit = {},
    onCloudPrivacyConfirm: () -> Unit = {},
    onCloudPrivacyCancel: () -> Unit = {},
    onOpenCloudSettings: () -> Unit = {},
    onCloudErrorDismiss: () -> Unit = {},
) {
    val spacing = LocalSpacing.current
    val configuration = LocalConfiguration.current
    val horizontalPadding = pageHorizontalPadding(configuration.screenWidthDp)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                // 全屏 Dialog 独立窗口：自己避让系统栏与手势条（同 LA-01）。
                .safeDrawingPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.imePadding(),
                    topBar = {
                        AppTopBar(
                            title = stringResource(R.string.roster_batch_title),
                            onNavigateBack = onDismiss,
                            backContentDescription = stringResource(R.string.roster_close),
                        )
                    },
                ) { contentPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = spacing.x3,
                                bottom = spacing.x7,
                            ),
                        verticalArrangement = Arrangement.spacedBy(spacing.x3),
                    ) {
                        val result = state.result
                        if (result != null) {
                            Text(
                                text = stringResource(
                                    R.string.roster_batch_result,
                                    result.addedCount,
                                    result.roleChangedCount,
                                    result.removedCount,
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            PrimaryButton(
                                text = stringResource(R.string.roster_batch_result_done),
                                onClick = onDismiss,
                                fillMaxWidth = true,
                            )
                        } else {
                            BatchInputAndPreview(
                                state = state,
                                cloudState = cloudState,
                                onTextChange = onTextChange,
                                onPreview = onPreview,
                                onApply = onApply,
                                onCloudPick = onCloudPick,
                            )
                        }
                    }
                }

                // 云识别弹层/进度遮罩与批量弹层同窗口，避免被系统 Dialog 层级盖住。
                CloudRosterOverlays(
                    state = cloudState,
                    onPrivacyConfirm = onCloudPrivacyConfirm,
                    onPrivacyCancel = onCloudPrivacyCancel,
                    onOpenCloudSettings = onOpenCloudSettings,
                    onErrorDismiss = onCloudErrorDismiss,
                )
            }
        }
    }
}

@Composable
private fun BatchInputAndPreview(
    state: RosterBatchUpdateState,
    cloudState: CloudRosterImportUiState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    onApply: () -> Unit,
    onCloudPick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    var promptCopied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    Text(
        text = stringResource(R.string.roster_batch_description),
        style = MaterialTheme.typography.bodySmall,
        color = colors.textSecondary,
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        SecondaryButton(
            text = stringResource(R.string.roster_batch_copy_prompt),
            onClick = {
                clipboard.setText(AnnotatedString(state.identityPrompt))
                promptCopied = true
            },
        )
        if (promptCopied) {
            Spacer(modifier = Modifier.width(spacing.x2))
            Text(
                text = stringResource(R.string.roster_batch_prompt_copied),
                style = MaterialTheme.typography.bodySmall,
                color = colors.success,
            )
        }
    }

    // M4：截图云端识别 → 结果自动填入下方输入框并触发四类差异预览。
    CloudRosterCaptureSection(
        onCloudPick = onCloudPick,
        cloudBusy = cloudState.isBusy || state.isApplying,
    )

    OutlinedTextField(
        value = state.rawText,
        onValueChange = onTextChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(text = stringResource(R.string.roster_batch_input_label)) },
        placeholder = { Text(text = stringResource(R.string.roster_batch_hint)) },
        minLines = 6,
        maxLines = 12,
        shape = shapes.input,
        textStyle = MaterialTheme.typography.bodyMedium,
    )
    PrimaryButton(
        text = stringResource(R.string.roster_batch_preview),
        onClick = onPreview,
        enabled = state.rawText.isNotBlank() && !state.isApplying,
        fillMaxWidth = true,
    )

    state.parsed?.let { parsed ->
        BatchParseMessages(parsed = parsed)
        val outcome = state.outcome
        if (outcome != null) {
            BatchOutcomePreview(outcome = outcome)
        }
        state.failure?.let { failure ->
            Text(
                text = stringResource(
                    when (failure) {
                        RosterBatchApplyError.AUTO_BACKUP_FAILED ->
                            R.string.roster_batch_apply_backup_failed
                        RosterBatchApplyError.WRITE_FAILED ->
                            R.string.roster_batch_apply_failed
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
        val ready = outcome is RosterReplaceOutcome.Ready
        if (ready) {
            PrimaryButton(
                text = stringResource(R.string.roster_batch_apply),
                onClick = onApply,
                enabled = !state.isApplying,
                loading = state.isApplying,
                fillMaxWidth = true,
            )
        }
    }
    Spacer(modifier = Modifier.height(spacing.x1))
}
