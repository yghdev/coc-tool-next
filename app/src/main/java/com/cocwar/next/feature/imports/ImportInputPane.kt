package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType

/**
 * 通道输入态（PRD FR-1.1）：赛事类型 / 多行文本 / 读剪贴板 / 选择 CSV 文件 / 截图入口。
 *
 * v2.0 结构：三张白卡（类型 / 文本 / 截图），卡之间 12dp，主操作固定在内容流末尾；
 * 卡内不再套卡，横向操作按钮并排放在同一张卡里。
 */
@Composable
internal fun ImportInputPane(
    state: ImportUiState.Editing,
    onTypeSelected: (WarType) -> Unit,
    onCsvTextChange: (String) -> Unit,
    onParseClicked: () -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseFile: () -> Unit,
    onCloudImport: () -> Unit = {},
    cloudBusy: Boolean = false,
    /** 分享一张截图给外部 AI（PRD FR-11.4）；与云端识别是两条不同路径。 */
    onShareScreenshot: () -> Unit = {},
    onScreenshotImport: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = spacing.x3,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        SectionCard(title = stringResource(R.string.imports_type_title)) {
            ImportTypeSelector(selected = state.type, onTypeSelected = onTypeSelected)
        }

        SectionCard(title = stringResource(R.string.imports_input_title)) {
            OutlinedTextField(
                value = state.csvText,
                onValueChange = onCsvTextChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(text = stringResource(R.string.imports_input_hint)) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = FontFamily.Monospace,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                minLines = MIN_INPUT_LINES,
                maxLines = MAX_INPUT_LINES,
            )
            Row(
                modifier = Modifier.padding(top = spacing.x2),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.imports_paste_clipboard),
                    onClick = onPasteClipboard,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.imports_choose_file),
                    onClick = onChooseFile,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // 截图来源一共有三种（应用内图库 / 系统相册 / 分享给外部 AI），
        // 但对用户是同一件事；合成一个入口，二级再选来源，避免三个并排按钮互相干扰。
        SectionCard(title = stringResource(R.string.imports_section_screenshot)) {
            SecondaryButton(
                text = if (cloudBusy) {
                    stringResource(R.string.imports_screenshot_import_busy)
                } else {
                    stringResource(R.string.imports_screenshot_import)
                },
                onClick = onScreenshotImport,
                enabled = !cloudBusy,
                fillMaxWidth = true,
            )
            Text(
                text = stringResource(R.string.imports_screenshot_import_hint),
                style = MaterialTheme.typography.bodySmall,
                color = LocalCocWarColors.current.textSecondary,
                modifier = Modifier.padding(top = spacing.x2),
            )
        }

        state.notice?.let { notice ->
            ImportSuccessStrip(message = importNoticeMessage(notice))
        }

        state.failure?.let { failure -> ImportFailureCard(failure = failure) }

        PrimaryButton(
            text = stringResource(R.string.imports_parse),
            onClick = onParseClicked,
            fillMaxWidth = true,
        )
    }
}

/** 解析中的占位态：只显示进度，不做假数据。 */
@Composable
internal fun ImportParsingPane(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingState(message = stringResource(R.string.imports_parsing))
    }
}

/** 「部落战 ↔ 联赛」切换（PRD FR-1.8）；预览页复用同一组件重新解析槽位。 */
@Composable
internal fun ImportTypeSelector(
    selected: WarType,
    onTypeSelected: (WarType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
        FilterChip(
            selected = selected == WarType.WAR,
            onClick = { onTypeSelected(WarType.WAR) },
            label = { Text(text = stringResource(R.string.imports_type_war)) },
            modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        )
        FilterChip(
            selected = selected == WarType.LEAGUE,
            onClick = { onTypeSelected(WarType.LEAGUE) },
            label = { Text(text = stringResource(R.string.imports_type_league)) },
            modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        )
    }
}

/** CSV 文本框默认可见行数（多行粘贴，无需先滚动）。 */
private const val MIN_INPUT_LINES = 6

/** CSV 文本框最大行数（超过内部滚动，不抢占整页）。 */
private const val MAX_INPUT_LINES = 14
