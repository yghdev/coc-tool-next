package com.cocwar.next.feature.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.components.InsetContainer
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.update.UpdateManifest

/**
 * 更新弹窗（PRD FR-13.4；大厂三要素：版本号 + 包体积 + 更新日志）。
 *
 * 四个阶段共用一个弹窗，按钮随状态换：
 * 1. 发现新版本 → 「立即更新」/「稍后」/「跳过此版本」；
 * 2. 下载中 → 进度 + 「取消下载」（不允许点外部关闭，避免误以为下载停了）；
 * 3. 需要授权 / 校验失败 → 对应动作（去开启 / 用浏览器下载）；
 * 4. 已交给系统安装器 → 只剩说明，安装本身在系统界面完成。
 *
 * 无状态：状态与回调全部由调用方注入，可在 Robolectric 里直接渲染。
 */
@Composable
internal fun UpdatePromptDialog(
    state: UpdateUiState,
    onInstall: () -> Unit,
    onCancel: () -> Unit,
    onOpenPermission: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenReleaseNotes: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit,
) {
    val manifest = state.manifest ?: return
    val install = state.installState
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val busy = install is UpdateInstallState.Downloading || install is UpdateInstallState.Verifying

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.surfaceElevated,
        title = {
            Text(
                text = stringResource(R.string.update_dialog_title, manifest.versionName),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
                Text(
                    text = stringResource(R.string.update_dialog_size, UpdateFormat.sizeMib(manifest.sizeBytes)),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
                UpdateNotes(manifest = manifest, onOpenReleaseNotes = onOpenReleaseNotes)
                UpdateProgress(state = state)
            }
        },
        confirmButton = {
            PrimaryButton(
                text = stringResource(state.confirmLabelRes()),
                onClick = when {
                    install is UpdateInstallState.Downloading -> onCancel
                    install is UpdateInstallState.Verifying -> ({} as () -> Unit)
                    install is UpdateInstallState.HandedToInstaller -> onDismiss
                    install is UpdateInstallState.Failed &&
                        install.reason == UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION -> onOpenPermission
                    install is UpdateInstallState.Failed &&
                        install.reason == UpdateInstallState.Failed.Failure.LAUNCH_FAILED -> onOpenBrowser
                    else -> onInstall
                },
                enabled = install !is UpdateInstallState.Verifying,
                tone = if (state.isPrimaryTonal()) PrimaryButtonTone.Tonal else PrimaryButtonTone.Filled,
            )
        },
        dismissButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(spacing.x1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 失败/交付后不再提供「跳过」：那是发现新版本时的选择。
                if (!busy && install is UpdateInstallState.Idle) {
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier.heightIn(min = sizes.minTouchTarget),
                    ) {
                        Text(
                            text = stringResource(R.string.update_dialog_skip),
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textTertiary,
                        )
                    }
                }
                if (install !is UpdateInstallState.HandedToInstaller) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = sizes.minTouchTarget),
                    ) {
                        Text(
                            text = stringResource(R.string.update_dialog_later),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        },
    )
}

/** 主按钮文案：一处映射，弹窗里不散落 when。 */
internal fun UpdateUiState.confirmLabelRes(): Int = when (val install = installState) {
    is UpdateInstallState.Downloading -> R.string.update_cancel
    is UpdateInstallState.Verifying -> R.string.update_verifying
    is UpdateInstallState.HandedToInstaller -> R.string.update_dialog_done
    is UpdateInstallState.Failed -> when (install.reason) {
        UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION -> R.string.update_permission_action
        UpdateInstallState.Failed.Failure.LAUNCH_FAILED -> R.string.update_open_browser
        else -> R.string.update_dialog_install
    }
    else -> R.string.update_dialog_install
}

/** 二级页的次要语气：取消下载、去开启授权这类动作不该用重色主按钮。 */
internal fun UpdateUiState.isPrimaryTonal(): Boolean = when (val install = installState) {
    is UpdateInstallState.Downloading,
    is UpdateInstallState.HandedToInstaller,
    is UpdateInstallState.Failed,
    -> true
    else -> false
}

/** 更新日志：最多 6 行，超出给外跳入口（PRD FR-13.4）。 */
@Composable
private fun UpdateNotes(manifest: UpdateManifest, onOpenReleaseNotes: () -> Unit) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val lines = UpdateFormat.notesLines(manifest.notes)
    if (lines.isEmpty() && manifest.notesUrl == null) return
    InsetContainer {
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
            Text(
                text = stringResource(R.string.update_dialog_notes_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            lines.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (UpdateFormat.notesTruncated(manifest.notes) && manifest.notesUrl != null) {
                TextButton(
                    onClick = onOpenReleaseNotes,
                    modifier = Modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                ) {
                    Text(
                        text = stringResource(R.string.update_dialog_notes_more),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accent,
                    )
                }
            }
        }
    }
}

@Preview(name = "更新弹窗 · 浅色", showBackground = true, widthDp = 360)
@Composable
private fun UpdatePromptPreview() {
    CocWarToolTheme {
        UpdatePromptDialog(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.AVAILABLE,
                manifest = PreviewManifest,
            ),
            onInstall = {},
            onCancel = {},
            onOpenPermission = {},
            onOpenBrowser = {},
            onOpenReleaseNotes = {},
            onSkip = {},
            onDismiss = {},
        )
    }
}

@Preview(name = "更新弹窗 · 深色", showBackground = true, widthDp = 360)
@Composable
private fun UpdatePromptDarkPreview() {
    CocWarToolTheme(themeMode = ThemeMode.DARK) {
        UpdatePromptDialog(
            state = UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.AVAILABLE,
                manifest = PreviewManifest,
                installState = UpdateInstallState.Downloading(2_400_000, 5_012_098),
            ),
            onInstall = {},
            onCancel = {},
            onOpenPermission = {},
            onOpenBrowser = {},
            onOpenReleaseNotes = {},
            onSkip = {},
            onDismiss = {},
        )
    }
}

/** Preview 专用样例值（不参与业务）。 */
private val PreviewManifest = UpdateManifest(
    versionCode = 33,
    versionName = "0.13.0-beta.1",
    publishedAt = 1765000000000L,
    notes = "- 新增应用内更新：发现新版本可直接在 App 内升级\n- 修复识别在部分机型上丢行\n- 备份导入更稳",
    notesUrl = "https://github.com/yghdev/coc-tool-next/releases",
    apkUrl = "https://github.com/yghdev/coc-tool-next/releases/download/v0.13.0-beta.1/zhanbu.apk",
    sizeBytes = 5_012_098L,
    sha256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786",
)
