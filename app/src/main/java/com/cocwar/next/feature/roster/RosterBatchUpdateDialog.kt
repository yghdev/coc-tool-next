package com.cocwar.next.feature.roster

import androidx.compose.foundation.background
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.roster.RosterReplaceOutcome

/**
 * 批量更新全屏弹层（PRD FR-6.8 / 6.9）：
 * 粘贴名单（外部 AI 或其他工具返回的文本都可以）→ 解析 → 四类差异预览 → 应用。
 *
 * 输入有两条路：粘贴名单，或从图库选一批 ROSTER 截图交给 App 内识别；
 * 识别完成后把「名字,职位」文本交给同一条 `onTextChange + onPreview` 链路。
 */
@Composable
internal fun RosterBatchUpdateDialog(
    state: RosterBatchUpdateState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    onApply: () -> Unit,
    onBackToEdit: () -> Unit = {},
    onDismiss: () -> Unit,
    screenshotState: RosterScreenshotUiState = RosterScreenshotUiState(),
    onPickScreenshots: () -> Unit = {},
    onReturnDecision: (Int, Boolean) -> Unit = { _, _ -> },
    onEditEntry: (Int, String, com.cocwar.next.domain.model.Role) -> Unit = { _, _, _ -> },
    /** 查看本批实际上传的行（PRD FR-7.7）；null = 无溯源图，不显示入口。 */
    onOpenTrace: (() -> Unit)? = null,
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
            val readyPlan = (state.outcome as? RosterReplaceOutcome.Ready)?.plan
            val reviewing = state.result == null && readyPlan != null
            Box(modifier = Modifier.fillMaxSize()) {
                Scaffold(
                    modifier = Modifier.imePadding(),
                    topBar = {
                        AppTopBar(
                            title = stringResource(
                                if (reviewing) R.string.roster_batch_review_title else R.string.roster_batch_title,
                            ),
                            onNavigateBack = if (reviewing) onBackToEdit else onDismiss,
                            backContentDescription = stringResource(
                                if (reviewing) R.string.roster_batch_review_back else R.string.roster_close,
                            ),
                        )
                    },
                ) { contentPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                            .then(
                                if (reviewing) Modifier else Modifier.verticalScroll(rememberScrollState()),
                            )
                            .padding(
                                start = horizontalPadding,
                                end = horizontalPadding,
                                top = spacing.x3,
                                bottom = spacing.x7,
                            ),
                        verticalArrangement = Arrangement.spacedBy(spacing.x3),
                    ) {
                        val result = state.result
                        when {
                            result != null -> {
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
                            }

                            readyPlan != null -> BatchReviewScreen(
                                plan = readyPlan,
                                isApplying = state.isApplying,
                                failure = state.failure,
                                onReturnDecision = onReturnDecision,
                                onEditEntry = { entry ->
                                    onEditEntry(entry.sourceIndex, entry.name, entry.role)
                                },
                                onApply = onApply,
                                onBackToEdit = onBackToEdit,
                                onOpenTrace = onOpenTrace,
                            )

                            else -> BatchInputAndPreview(
                                state = state,
                                onTextChange = onTextChange,
                                onPreview = onPreview,
                                screenshotState = screenshotState,
                                onPickScreenshots = onPickScreenshots,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatchInputAndPreview(
    state: RosterBatchUpdateState,
    onTextChange: (String) -> Unit,
    onPreview: () -> Unit,
    screenshotState: RosterScreenshotUiState,
    onPickScreenshots: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    var promptCopied by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    (screenshotState.recognition as? RosterRecognitionUi.Running)?.let { running ->
        val target = if (running.total == 0) 0f else running.done.toFloat() / running.total
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shapes.inset)
                .background(colors.infoContainer)
                .padding(horizontal = spacing.x3, vertical = spacing.x2),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.roster_batch_from_screenshots_running_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onInfoContainer,
                )
                Text(
                    text = stringResource(R.string.roster_batch_from_screenshots_running_count, running.done, running.total),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onInfoContainer,
                )
            }
            LinearProgressIndicator(
                progress = { target },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(shapes.inset),
                color = colors.info,
                trackColor = colors.infoContainer,
            )
            Text(
                text = stringResource(R.string.roster_batch_from_screenshots_running_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onInfoContainer,
            )
        }
    }
    (screenshotState.recognition as? RosterRecognitionUi.Failed)?.let { failed ->
        Text(
            text = failed.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }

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
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = onPickScreenshots,
            enabled = screenshotState.recognition !is RosterRecognitionUi.Running,
        ) {
            Text(stringResource(R.string.roster_batch_from_screenshots))
        }
        TextButton(
            onClick = {
                clipboard.setText(AnnotatedString(state.identityPrompt))
                promptCopied = true
            },
        ) {
            Text(stringResource(R.string.roster_batch_copy_prompt))
        }
        if (promptCopied) {
            Spacer(modifier = Modifier.width(spacing.x2))
            Text(
                text = stringResource(R.string.roster_batch_prompt_copied),
                style = MaterialTheme.typography.bodySmall,
                color = colors.success,
            )
        }
    }
    PrimaryButton(
        text = stringResource(R.string.roster_batch_preview),
        onClick = onPreview,
        enabled = state.rawText.isNotBlank() && !state.isApplying,
        fillMaxWidth = true,
    )

    state.parsed?.let { parsed ->
        BatchParseMessages(parsed = parsed)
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
    }
    Spacer(modifier = Modifier.height(spacing.x1))
}