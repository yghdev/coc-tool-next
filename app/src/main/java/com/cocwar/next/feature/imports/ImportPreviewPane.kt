package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalCocWarShapes

/**
 * 预览态（PRD FR-1.3 / 1.4 / 1.5 / 1.8 / 1.10）：
 * 类型切换、看不清红条、解析提示、自动取名预告、逐行身份 + 保存条。
 *
 * 无状态：所有数据来自 [ImportPreviewData]，保存中由 [saving] 控制防重显示。
 */
@Composable
internal fun ImportPreviewPane(
    type: WarType,
    data: ImportPreviewData,
    saving: Boolean,
    /** OCR 原图（spec 7.7）；手输 / CSV 通道为空，此时不显示原图区。 */
    sourceImages: List<android.net.Uri> = emptyList(),
    onTypeSelected: (WarType) -> Unit,
    onSave: () -> Unit,
    onBackToInput: () -> Unit,
    onEditIdentity: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        var viewerIndex by remember { mutableStateOf<Int?>(null) }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                end = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                top = LocalSpacing.current.x3,
                bottom = LocalSpacing.current.x3,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
                    SectionTitle(text = stringResource(R.string.imports_type_title))
                    ImportTypeSelector(selected = type, onTypeSelected = onTypeSelected)
                }
            }
            if (data.unclearCount > 0) {
                item {
                    Banner(
                        text = stringResource(R.string.imports_unclear_banner, data.unclearCount),
                        container = MaterialTheme.colorScheme.errorContainer,
                        content = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            if (data.leagueFull) {
                item {
                    Banner(
                        text = stringResource(R.string.imports_league_full_banner),
                        container = MaterialTheme.colorScheme.errorContainer,
                        content = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            val nameHint = data.nextNameHint
            if (nameHint != null && !data.leagueFull) {
                item {
                    Text(
                        text = stringResource(R.string.imports_auto_name, nameHint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.imports_rows_count, data.rows.size),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            if (sourceImages.isNotEmpty()) {
                item {
                    SourceImageStrip(
                        uris = sourceImages,
                        onOpen = { index -> viewerIndex = index },
                    )
                }
            }
            if (data.warnings.isNotEmpty()) {
                item { WarningsCard(warnings = data.warnings) }
            }
            items(items = data.rows, key = { row -> row.rank }) { row ->
                ImportRowCard(
                    row = row,
                    onEditIdentity = { onEditIdentity(row.rank) },
                )
            }
            val saveFailure = data.saveFailure
            if (saveFailure != null && !saving) {
                item { ImportFailureCard(failure = saveFailure) }
            }
        }
        SaveBar(
            saving = saving,
            saveEnabled = !data.leagueFull,
            onSave = onSave,
            onBackToInput = onBackToInput,
        )
        val openIndex = viewerIndex
        if (openIndex != null) {
            SourceImageViewer(
                uris = sourceImages,
                initialIndex = openIndex,
                onDismiss = { viewerIndex = null },
            )
        }
    }
}

@Composable
private fun SaveBar(
    saving: Boolean,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    onBackToInput: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalSpacing.current.x4, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onBackToInput,
                enabled = !saving,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                Text(text = stringResource(R.string.imports_back_to_input))
            }
            Button(
                onClick = onSave,
                enabled = saveEnabled && !saving,
                modifier = Modifier
                    .weight(2f)
                    .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
            ) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(LocalCocWarSizes.current.buttonProgressSize),
                        strokeWidth = LocalCocWarSizes.current.buttonProgressStroke,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        text = stringResource(R.string.imports_saving),
                        modifier = Modifier.padding(start = LocalSpacing.current.x2),
                    )
                } else {
                    Text(text = stringResource(R.string.imports_save))
                }
            }
        }
    }
}

@Composable
private fun Banner(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = container,
        contentColor = content,
        shape = LocalCocWarShapes.current.card,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = LocalSpacing.current.x4, vertical = 10.dp),
        )
    }
}

@Composable
private fun WarningsCard(warnings: List<String>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = LocalCocWarShapes.current.card,
    ) {
        Column(modifier = Modifier.padding(horizontal = LocalSpacing.current.x4, vertical = 10.dp)) {
            Text(
                text = stringResource(R.string.imports_warnings_title),
                style = MaterialTheme.typography.titleSmall,
            )
            warnings.forEach { warning ->
                Text(
                    text = "· $warning",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = LocalSpacing.current.x1),
                )
            }
        }
    }
}
