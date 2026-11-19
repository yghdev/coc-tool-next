package com.cocwar.next.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.core.platform.ocr.OcrEngineKind

/**
 * 设置 → 在线识别 Key（v3.5 FR-7）：两家云端引擎各一张卡片，
 * 输入即保存到本机加密存储（PRD 7.8：Key 不进备份、不离开设备）。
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
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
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
            Text(
                text = stringResource(R.string.ocr_engine_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textSecondary,
            )
            OcrKeyCard(
                label = stringResource(R.string.ocr_dashscope_label),
                configured = state.dashscopeConfigured,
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
            )
            OcrKeyCard(
                label = stringResource(R.string.ocr_deepseek_label),
                configured = state.deepseekConfigured,
                onSave = { key ->
                    viewModel.save(
                        OcrEngineKind.DEEPSEEK,
                        key,
                        onSaved = { messageId = R.string.ocr_saved },
                        onError = { res -> messageId = res },
                    )
                },
                onClear = {
                    viewModel.clear(OcrEngineKind.DEEPSEEK, onCleared = { messageId = R.string.ocr_cleared })
                },
            )
            messageId?.let { res ->
                Text(
                    text = stringResource(res),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (res == R.string.ocr_key_save_failed) {
                        LocalCocWarColors.current.error
                    } else {
                        LocalCocWarColors.current.textSecondary
                    },
                )
            }
        }
    }
}

/** 一家引擎的 Key 卡片：标题 + 配置状态 + 输入框 + 保存/清除。 */
@Composable
private fun OcrKeyCard(
    label: String,
    configured: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    SectionCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.textPrimary,
                )
                Text(
                    text = stringResource(if (configured) R.string.ocr_configured else R.string.ocr_not_configured),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (configured) colors.textSecondary else colors.textTertiary,
                )
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(stringResource(R.string.ocr_key_hint)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.ocr_clear),
                    onClick = onClear,
                    enabled = configured,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                PrimaryButton(
                    text = stringResource(R.string.ocr_save),
                    onClick = { onSave(input) },
                    enabled = input.isNotBlank(),
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                    tone = PrimaryButtonTone.Tonal,
                )
            }
        }
    }
}
