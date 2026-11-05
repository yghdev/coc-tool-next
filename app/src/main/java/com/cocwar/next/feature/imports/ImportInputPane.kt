package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.imports.cloud.CloudCaptureSection
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import androidx.compose.ui.platform.LocalConfiguration
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 通道输入态（PRD FR-1.1）：多行文本 / 读剪贴板 / 选择 CSV 文件 + 赛事类型。
 *
 * 文案与状态全部来自 [ImportUiState.Editing]；按钮回调由外层接线（剪贴板与 SAF
 * 需要 Activity 环境，因此不放在内容层）。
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
    onPickFromGallery: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = LocalSpacing.current.x3,
            ),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3),
    ) {
        SectionTitle(text = stringResource(R.string.imports_type_title))
        ImportTypeSelector(selected = state.type, onTypeSelected = onTypeSelected)

        OutlinedTextField(
            value = state.csvText,
            onValueChange = onCsvTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 160.dp),
            label = { Text(text = stringResource(R.string.imports_input_title)) },
            placeholder = { Text(text = stringResource(R.string.imports_input_hint)) },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
            minLines = 6,
            maxLines = 14,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
            OutlinedButton(
                onClick = onPasteClipboard,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.imports_paste_clipboard))
            }
            OutlinedButton(
                onClick = onChooseFile,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.imports_choose_file))
            }
        }

        // M4 云端通道：截图会上传到用户配置的服务商，按钮与提示文案都强调这一点。
        CloudCaptureSection(onCloudImport = onCloudImport, cloudBusy = cloudBusy)

        // 截图存在应用私有目录，系统相册选不到；这是进入识别链路的专用入口。
        OutlinedButton(
            onClick = onPickFromGallery,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.imports_pick_from_gallery))
        }
        Text(
            text = stringResource(R.string.imports_pick_from_gallery_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedButton(
            onClick = onShareScreenshot,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.imports_share_screenshot))
        }
        Text(
            text = stringResource(R.string.imports_share_screenshot_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        state.notice?.let { notice ->
            Text(
                text = importNoticeMessage(notice),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        state.failure?.let { failure -> ImportFailureCard(failure = failure) }

        Button(
            onClick = onParseClicked,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        ) {
            Text(text = stringResource(R.string.imports_parse))
        }
    }
}

/** 解析中的占位态：只显示进度，不做假数据。 */
@Composable
internal fun ImportParsingPane(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.imports_parsing),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = LocalSpacing.current.x4),
        )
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

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
