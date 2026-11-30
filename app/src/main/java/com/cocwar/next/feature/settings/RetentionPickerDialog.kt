package com.cocwar.next.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.capture.ScreenshotRetention

/**
 * 截图保留期选择弹层（PRD FR-11.8）。
 *
 * 用单选而不是滑块：天数选项少且离散，单选一眼看全；
 * 「从不清理」与具体天数并列，用户不需要先理解「关闭」是哪个值。
 */
@Composable
internal fun RetentionPickerDialog(
    current: ScreenshotRetention,
    onSelect: (ScreenshotRetention) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = LocalSpacing.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_retention_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
                Text(
                    text = stringResource(R.string.settings_retention_dialog_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = spacing.x2),
                )
                ScreenshotRetention.entries.forEach { option ->
                    RetentionOption(
                        option = option,
                        selected = option == current,
                        onClick = { onSelect(option) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.settings_retention_cancel))
            }
        },
    )
}

/** 单个保留期选项：整行可点，触控高度走 token。 */
@Composable
private fun RetentionOption(
    option: ScreenshotRetention,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            text = if (option.isNever) {
                stringResource(R.string.settings_retention_never)
            } else {
                stringResource(R.string.settings_retention_days, option.days)
            },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
