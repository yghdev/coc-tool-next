package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 截图来源选择（PRD FR-9 / FR-11.4）。
 *
 * 三种来源对用户其实是同一件事的三种入口，合成一个二级选择：
 * 1. 应用内截图图库（滚动截屏的产物，系统相册看不到）；
 * 2. 系统相册（用户自己截的图）；
 * 3. 分享给外部 AI（不经过本应用上传）。
 */
@Composable
internal fun ScreenshotSourceDialog(
    onPickFromGallery: () -> Unit,
    onPickFromAlbum: () -> Unit,
    onShareToExternal: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.imports_screenshot_source_title)) },
        text = {
            Column {
                SourceOption(
                    title = stringResource(R.string.imports_screenshot_source_gallery),
                    hint = stringResource(R.string.imports_screenshot_source_gallery_hint),
                    onClick = onPickFromGallery,
                )
                SourceOption(
                    title = stringResource(R.string.imports_screenshot_source_album),
                    hint = stringResource(R.string.imports_screenshot_source_album_hint),
                    onClick = onPickFromAlbum,
                )
                SourceOption(
                    title = stringResource(R.string.imports_screenshot_source_share),
                    hint = stringResource(R.string.imports_screenshot_source_share_hint),
                    onClick = onShareToExternal,
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.imports_screenshot_source_cancel))
            }
        },
    )
}

@Composable
private fun SourceOption(title: String, hint: String, onClick: () -> Unit) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.x2),
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
