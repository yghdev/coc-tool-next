package com.cocwar.next.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.repository.UpdateInstallState

/**
 * 弹窗下半部分的「当前进展」：进度条 / 校验中 / 已交付 / 已取消 / 失败原因。
 *
 * 只在自己这一块里读 Token 与文案，弹窗主体因此保持短小；
 * 进度区加 liveRegion，无障碍朗读会在百分比变化时播报。
 */
@Composable
internal fun UpdateProgress(state: UpdateUiState) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    when (val install = state.installState) {
        is UpdateInstallState.Downloading -> Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            LinearProgressIndicator(
                progress = { install.fraction },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = stringResource(
                    R.string.update_downloading_progress,
                    UpdateFormat.progressPercent(install.downloadedBytes, install.totalBytes),
                    UpdateFormat.sizeMib(install.downloadedBytes),
                    UpdateFormat.sizeMib(install.totalBytes),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }

        is UpdateInstallState.Verifying -> Text(
            text = stringResource(R.string.update_verifying),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        is UpdateInstallState.HandedToInstaller -> Text(
            text = stringResource(R.string.update_handed_to_installer),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        is UpdateInstallState.Cancelled -> Text(
            text = stringResource(R.string.update_cancelled),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
        )

        is UpdateInstallState.Failed -> Column(
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            Text(
                text = stringResource(install.reason.messageRes()),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
            if (install.reason != UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION) {
                Text(
                    text = stringResource(R.string.update_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            }
        }

        UpdateInstallState.Idle -> Unit
    }
}

/** 失败原因 → 文案资源；一处映射，界面不散落 when。 */
internal fun UpdateInstallState.Failed.Failure.messageRes(): Int = when (this) {
    UpdateInstallState.Failed.Failure.NETWORK -> R.string.update_failed_network
    UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION -> R.string.update_permission_body
    UpdateInstallState.Failed.Failure.SIZE -> R.string.update_failed_size
    UpdateInstallState.Failed.Failure.SHA256 -> R.string.update_failed_sha256
    UpdateInstallState.Failed.Failure.PACKAGE -> R.string.update_failed_package
    UpdateInstallState.Failed.Failure.VERSION_CODE -> R.string.update_failed_version
    UpdateInstallState.Failed.Failure.LAUNCH_FAILED -> R.string.update_failed_launch
}

@Preview(name = "下载进度 · 浅色", showBackground = true, widthDp = 360)
@Composable
private fun UpdateProgressPreview() {
    CocWarToolTheme {
        UpdateProgress(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                installState = UpdateInstallState.Downloading(2_400_000, 5_012_098),
            ),
        )
    }
}

@Preview(name = "校验失败 · 深色", showBackground = true, widthDp = 360)
@Composable
private fun UpdateFailedDarkPreview() {
    CocWarToolTheme(themeMode = ThemeMode.DARK) {
        UpdateProgress(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                installState = UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.SHA256),
            ),
        )
    }
}
