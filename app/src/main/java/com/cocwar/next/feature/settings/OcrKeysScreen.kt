package com.cocwar.next.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.platform.ocr.OcrEngineKind
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.InsetContainer
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 设置 → 在线识别 Key（v3.5 FR-7）：百炼一家引擎一张卡，
 * 输入即保存到本机加密存储（PRD 7.8：Key 不进备份、不离开设备）。
 *
 * 页面结构（v0.13 视觉精修）：
 * 1. 顶部状态卡回答「现在能不能识别」；
 * 2. Key 卡：标签 + 可见性切换 + 保存/清除，状态用胶囊标签而不是裸文字；
 * 3. 关于在线识别：只上传裁剪图 + 不配置也能用的替代路径，
 *    避免用户以为必须付费才能用；
 * 4. 清除走二次确认（spec 10.4：不可逆动作写清影响面）。
 *
 * 状态与界面分离：[OcrKeysScreen] 只接 ViewModel，[OcrKeysContent] 接收纯状态与回调，
 * 因此可以在 Robolectric 里不启动 Hilt 直接渲染。
 *
 * @param onNavigateBack 返回上一页
 */
@Composable
fun OcrKeysScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OcrKeysViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // 结果提示用资源 id：回调发生在组合外，不能在里面调 stringResource。
    var messageId by rememberSaveable { mutableStateOf<Int?>(null) }
    OcrKeysContent(
        state = state,
        messageId = messageId,
        onNavigateBack = onNavigateBack,
        onSave = { key ->
            viewModel.save(
                OcrEngineKind.DASHSCOPE,
                key,
                onSaved = { messageId = R.string.ocr_saved },
                onError = { res -> messageId = res },
            )
        },
        onClear = {
            viewModel.clear(OcrEngineKind.DASHSCOPE, onCleared = { messageId = R.string.ocr_cleared })
        },
        modifier = modifier,
    )
}

/**
 * 无状态内容层：所有状态由参数传入，回调由上层注入。
 *
 * @param messageId 保存/清除的结果文案资源 id；null = 不显示提示
 * @param onSave 保存输入框里的 Key（明文只在页面内停留）
 * @param onClear 确认后清除已保存的 Key
 */
@Composable
internal fun OcrKeysContent(
    state: OcrKeysUiState,
    messageId: Int?,
    onNavigateBack: () -> Unit,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var clearConfirmVisible by rememberSaveable { mutableStateOf(false) }
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.settings_ocr_title),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            OcrStatusCard(configured = state.dashscopeConfigured)

            SectionHeader(title = stringResource(R.string.ocr_dashscope_label))
            OcrKeyCard(
                configured = state.dashscopeConfigured,
                busy = state.busy,
                onSave = onSave,
                onClear = { clearConfirmVisible = true },
            )
            if (messageId != null) {
                OcrMessage(
                    text = stringResource(messageId),
                    isError = messageId == R.string.ocr_key_save_failed,
                )
            }

            SectionHeader(title = stringResource(R.string.ocr_about_section))
            OcrNoteCard(
                icon = Icons.Outlined.Info,
                title = stringResource(R.string.ocr_privacy_title),
                body = stringResource(R.string.ocr_privacy_body),
            )
            OcrNoteCard(
                icon = Icons.Outlined.CheckCircle,
                title = stringResource(R.string.ocr_fallback_title),
                body = stringResource(R.string.ocr_fallback_body),
            )
        }
    }

    if (clearConfirmVisible) {
        ConfirmDialog(
            title = stringResource(R.string.ocr_clear_confirm_title),
            message = stringResource(R.string.ocr_clear_confirm_body),
            confirmLabel = stringResource(R.string.ocr_clear_confirm_action),
            dismissLabel = stringResource(R.string.settings_retention_cancel),
            destructive = true,
            onConfirm = {
                clearConfirmVisible = false
                onClear()
            },
            onDismiss = { clearConfirmVisible = false },
        )
    }
}

/**
 * 顶部状态卡：供应商 + 状态标签 + 一句结论。
 *
 * 已配置时给正向语气（可以识别了），未配置时给提醒语气但**不报警**：
 * 不配置 Key 仍有粘贴 CSV 与外部 AI 两条路径，这一点由下面的说明卡负责。
 */
@Composable
private fun OcrStatusCard(configured: Boolean) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Text(
                    text = stringResource(R.string.ocr_dashscope_provider),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(
                    label = stringResource(
                        if (configured) R.string.ocr_status_available else R.string.ocr_status_missing,
                    ),
                    tone = if (configured) StatusTone.Positive else StatusTone.Warning,
                    leadingIcon = if (configured) Icons.Outlined.CheckCircle else Icons.Outlined.Warning,
                )
            }
            Text(
                text = stringResource(R.string.ocr_engine_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/**
 * 一家引擎的 Key 卡片：状态 + 输入框（可切换可见）+ 保存/清除。
 *
 * 输入框默认按密码处理：Key 是一次性粘贴的长串，明文显示在屏幕上没有好处；
 * 用户仍可点「显示」核对。保存后清空输入框，避免旧值残留被再次提交。
 */
@Composable
private fun OcrKeyCard(
    configured: Boolean,
    busy: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    var revealed by rememberSaveable { mutableStateOf(false) }
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    SectionCard {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                Text(
                    text = stringResource(R.string.ocr_key_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f),
                )
                StatusChip(
                    label = stringResource(
                        if (configured) R.string.ocr_configured else R.string.ocr_not_configured,
                    ),
                    tone = if (configured) StatusTone.Positive else StatusTone.Neutral,
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.ocr_key_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                singleLine = true,
                shape = shapes.input,
                textStyle = MaterialTheme.typography.bodyMedium,
                visualTransformation = if (revealed) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                trailingIcon = {
                    // 用文字切换而不是眼睛图标：核心图标库里没有 Visibility，
                    // 拿别的图标硬凑会让人误读；「显示 / 隐藏」本身就是清楚的动作名。
                    TextButton(
                        onClick = { revealed = !revealed },
                        modifier = Modifier.heightIn(min = sizes.minTouchTarget),
                    ) {
                        Text(
                            text = stringResource(if (revealed) R.string.ocr_hide else R.string.ocr_show),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    cursorColor = colors.accent,
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
            )
            Text(
                text = stringResource(R.string.ocr_key_stored_hint),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.ocr_clear),
                    onClick = onClear,
                    enabled = configured && !busy,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.ocr_save),
                    onClick = {
                        onSave(input)
                        input = ""
                    },
                    enabled = input.isNotBlank() && !busy,
                    loading = busy,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1.4f),
                    tone = PrimaryButtonTone.Tonal,
                )
            }
        }
    }
}

/** 说明卡：图标容器 + 标题 + 一段正文，用于隐私与替代路径。 */
@Composable
private fun OcrNoteCard(
    icon: ImageVector,
    title: String,
    body: String,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    SectionCard {
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .size(sizes.iconContainerSize)
                    .background(color = colors.surfaceSecondary, shape = shapes.inset),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.chevronSize),
                    tint = colors.textSecondary,
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/** 保存/清除的结果提示：错误用错误容器，成功用中性文字，避免整页跳红色。 */
@Composable
private fun OcrMessage(text: String, isError: Boolean) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    if (isError) {
        InsetContainer {
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    } else {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.padding(horizontal = spacing.x1),
        )
    }
}
