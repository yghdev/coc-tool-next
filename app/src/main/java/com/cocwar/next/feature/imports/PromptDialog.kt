package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 提示词弹层（PRD FR-1.9 / FR-9.1 / FR-9.2）：
 * 按当前赛事类型 + 在册名单生成，显示「已注入 N 个在册名字」，一键复制。
 */
@Composable
internal fun PromptDialog(
    prompt: ImportPromptUi,
    onSwitchKind: (PromptKind) -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.imports_prompt_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2)) {
                    FilterChip(
                        selected = prompt.kind == PromptKind.WAR_REPORT,
                        onClick = { onSwitchKind(PromptKind.WAR_REPORT) },
                        label = { Text(text = stringResource(R.string.imports_prompt_war)) },
                        modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                    )
                    FilterChip(
                        selected = prompt.kind == PromptKind.ROSTER,
                        onClick = { onSwitchKind(PromptKind.ROSTER) },
                        label = { Text(text = stringResource(R.string.imports_prompt_roster)) },
                        modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                    )
                }
                if (prompt.loading) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.imports_prompt_loading),
                            modifier = Modifier.padding(start = LocalSpacing.current.x3),
                        )
                    }
                } else {
                    Text(
                        text = stringResource(R.string.imports_prompt_injected, prompt.injectedCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    ) {
                        SelectionContainer {
                            Text(
                                text = prompt.text,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                ),
                                modifier = Modifier
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(LocalSpacing.current.x3),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onCopy,
                enabled = !prompt.loading && prompt.text.isNotBlank(),
            ) {
                Text(text = stringResource(R.string.imports_prompt_copy))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.imports_prompt_close))
            }
        },
    )
}
