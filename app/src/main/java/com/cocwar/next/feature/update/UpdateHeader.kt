package com.cocwar.next.feature.update

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.update.UpdateManifest

/**
 * 设置页「版本」行（PRD FR-13.4）。
 *
 * 大厂做法：把版本号本身变成**唯一的更新入口**——用户想升级时第一反应就是点版本号。
 * 因此这一行可点；行尾胶囊显示当前版本，副标题随状态变化并附「上次检查」。
 *
 * @param onCheck 点击检查更新（手动检查永远给结论，即使该版本被跳过）
 */
@Composable
internal fun UpdateHeader(
    state: UpdateUiState,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val status = statusText(state)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowSingleLine)
            .clickable(role = Role.Button, onClick = onCheck)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        IconContainer()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = stringResource(R.string.update_row_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = secondaryText(state, status),
                style = MaterialTheme.typography.bodySmall,
                color = if (state.rowStatus == UpdateRowStatus.FAILED) colors.error else colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        StatusChip(
            label = state.installedVersionName,
            tone = statusTone(state),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textTertiary,
        )
    }
}

/** 行尾胶囊的语气：有新版本用信息色，失败用错误色，已是最新用正向色。 */
internal fun statusTone(state: UpdateUiState): StatusTone = when (state.rowStatus) {
    UpdateRowStatus.AVAILABLE -> StatusTone.Info
    UpdateRowStatus.FAILED -> StatusTone.Danger
    UpdateRowStatus.LATEST -> StatusTone.Positive
    UpdateRowStatus.NO_RELEASE, UpdateRowStatus.CHECKING, UpdateRowStatus.IDLE -> StatusTone.Neutral
}

/** 状态短语：无障碍朗读与副标题共用一处，避免两种说法。 */
@Composable
internal fun statusText(state: UpdateUiState): String = when (state.rowStatus) {
    UpdateRowStatus.CHECKING -> stringResource(R.string.update_row_checking)
    UpdateRowStatus.LATEST -> stringResource(R.string.update_row_latest)
    UpdateRowStatus.FAILED -> stringResource(R.string.update_row_failed)
    UpdateRowStatus.NO_RELEASE -> stringResource(R.string.update_row_no_release)
    UpdateRowStatus.IDLE -> stringResource(R.string.update_last_check_never)
    UpdateRowStatus.AVAILABLE -> {
        val name = state.availableVersionName.orEmpty()
        if (state.skipped) {
            stringResource(R.string.update_row_skipped, name)
        } else {
            stringResource(R.string.update_row_available, name)
        }
    }
}

/** 副标题 = 状态 + 上次检查时刻；没有检查过就不显示时间。 */
@Composable
private fun secondaryText(state: UpdateUiState, status: String): String {
    val checkedAt = state.lastCheckedAt ?: return status
    return status + " · " + stringResource(
        R.string.update_last_check,
        UpdateFormat.lastCheckedLabel(checkedAt),
    )
}

/** 图标容器与设置页其它行一致（28dp + 次级面 + inset 圆角）。 */
@Composable
private fun IconContainer() {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    Box(
        modifier = Modifier
            .size(sizes.iconContainerSize)
            .background(color = colors.surfaceSecondary, shape = shapes.inset),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            modifier = Modifier.size(sizes.chevronSize),
            tint = colors.textSecondary,
        )
    }
}

@Preview(name = "版本行 · 发现新版本", showBackground = true, widthDp = 360)
@Composable
private fun UpdateHeaderAvailablePreview() {
    CocWarToolTheme {
        UpdateHeader(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.AVAILABLE,
                manifest = PreviewRowManifest,
                lastCheckedAt = 1_765_000_000_000L,
            ),
            onCheck = {},
        )
    }
}

@Preview(name = "版本行 · 深色失败", showBackground = true, widthDp = 360)
@Composable
private fun UpdateHeaderFailedDarkPreview() {
    CocWarToolTheme(themeMode = ThemeMode.DARK) {
        UpdateHeader(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.FAILED,
            ),
            onCheck = {},
        )
    }
}

private val PreviewRowManifest = UpdateManifest(
    versionCode = 33,
    versionName = "0.13.0-beta.1",
    publishedAt = null,
    notes = null,
    notesUrl = null,
    apkUrl = "https://github.com/yghdev/coc-tool-next/releases/download/v0.13.0-beta.1/zhanbu.apk",
    sizeBytes = 5_012_098L,
    sha256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786",
)
