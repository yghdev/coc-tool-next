package com.cocwar.next.feature.imports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ChoiceChip
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType

/**
 * 通道输入态（PRD FR-1.1 / UI-DESIGN-SPEC 7.7.1）：材料卡 → 主按钮 → 路由说明。
 *
 * 页面只有一个材料卡，形态由模式决定（CSV / 截图），主按钮跟着模式走：
 * 截图模式是「分享 N 张给外部 AI」（没有材料时置灰），CSV 模式是「解析并预览」。
 * v3.4 起 App 内不做识别：截图模式的产物交给外部 AI，CSV 再粘回来。
 */
@Composable
internal fun ImportInputPane(
    state: ImportUiState.Editing,
    /** 导入模式（v2.4）：决定材料卡形态与主按钮文案。 */
    mode: ImportMode = ImportMode.CSV,
    /** 截图模式下当前选中的批次；CSV 模式下恒为 null。 */
    batch: ScreenshotBatchUi? = null,
    /** 选中的是不是最新一批：只影响标题写「最新一批」还是「N 张截图」。 */
    isLatestBatch: Boolean = true,
    onTypeSelected: (WarType) -> Unit,
    onCsvTextChange: (String) -> Unit,
    onParseClicked: () -> Unit,
    onPasteClipboard: () -> Unit,
    onChooseFile: () -> Unit,
    /** 空态里的「从系统相册选一张」（相册没有批次概念，选完直接分享）。 */
    onPickFromAlbum: () -> Unit = {},
    /** 换材料：打开整批选择器。 */
    onChangeBatch: () -> Unit = {},
    /** 主按钮：把当前批次（整批截图 + 提示词）分享给外部 AI。 */
    onShareBatch: () -> Unit = {},
    /** 外部 AI 回程接续条的张数（spec 7.7.7）；null 表示不显示。 */
    externalAiStrip: Int? = null,
    /** 图库里的批次都已导入时的空态（阶段3B）；null = 没有截图或还有可用批次。 */
    materialEmpty: ScreenshotMaterialEmpty? = null,
    /** 在 App 内识别（v3.5 FR-7）：过程态；null = 空闲。 */
    recognition: RecognitionUi? = null,
    /** 识别主按钮：对当前选中批次发起云端 OCR。 */
    onRecognize: () -> Unit = {},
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
        externalAiStrip?.let { count ->
            ExternalAiReturnStrip(count = count, onPaste = onPasteClipboard)
        }

        ImportMaterialCard(
            mode = mode,
            state = state,
            batch = batch,
            isLatestBatch = isLatestBatch,
            onTypeSelected = onTypeSelected,
            onCsvTextChange = onCsvTextChange,
            onPasteClipboard = onPasteClipboard,
            onChooseFile = onChooseFile,
            onChangeBatch = onChangeBatch,
            onPickScreenshot = onPickFromAlbum,
            materialEmpty = materialEmpty,
        )

        state.notice?.let { notice ->
            ImportSuccessStrip(message = importNoticeMessage(notice))
        }

        state.failure?.let { failure ->
            ImportFailureCard(failure = failure)
        }

        PrimaryButton(
            text = if (mode == ImportMode.CSV) {
                stringResource(R.string.imports_parse)
            } else if (batch != null) {
                stringResource(R.string.imports_share_cta, batch.count)
            } else {
                stringResource(R.string.imports_share_cta_empty)
            },
            onClick = if (mode == ImportMode.SCREENSHOT) onShareBatch else onParseClicked,
            enabled = mode != ImportMode.SCREENSHOT || batch != null,
            fillMaxWidth = true,
        )

        // v3.5 FR-7：识别是外部 AI 的替代通道，不抢主按钮——放在分享按钮下方。
        if (mode == ImportMode.SCREENSHOT) {
            SecondaryButton(
                text = stringResource(R.string.imports_recognize_cta),
                onClick = onRecognize,
                enabled = batch != null && recognition !is RecognitionUi.Running,
                fillMaxWidth = true,
            )
            recognition?.let { RecognitionStatusStrip(recognition = it) }
            Text(
                text = stringResource(R.string.imports_route_hint_share),
                style = MaterialTheme.typography.labelSmall,
                color = LocalCocWarColors.current.textTertiary,
            )
        }
    }
}

/** 外部 AI 回程接续条：告诉用户「材料已经出去了，拿到 CSV 往这儿贴」。 */
@Composable
private fun ExternalAiReturnStrip(count: Int, onPaste: () -> Unit) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(LocalCocWarShapes.current.inset)
            .background(colors.infoContainer)
            .padding(horizontal = spacing.x3, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.imports_external_ai_strip, count),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onInfoContainer,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onPaste) {
            Text(text = stringResource(R.string.imports_external_ai_paste))
        }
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
        ChoiceChip(
            label = stringResource(R.string.imports_type_war),
            selected = selected == WarType.WAR,
            onClick = { onTypeSelected(WarType.WAR) },
        )
        ChoiceChip(
            label = stringResource(R.string.imports_type_league),
            selected = selected == WarType.LEAGUE,
            onClick = { onTypeSelected(WarType.LEAGUE) },
        )
    }
}
