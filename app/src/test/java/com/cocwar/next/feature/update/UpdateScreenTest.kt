package com.cocwar.next.feature.update

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateManifest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 版本行与更新弹窗的渲染测试（PRD FR-13.4）。
 *
 * 只测无状态组件：状态与回调由测试注入，不联网、不启动 Hilt，
 * 因此可以在 Robolectric 里把每种状态都画一遍。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class UpdateScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `版本行点一下触发检查`() {
        var checks = 0
        setHeader(UpdateUiState(installedVersionName = "0.12.3-beta.1"), onCheck = { checks++ })

        composeRule.onNodeWithText("版本").assertIsDisplayed()
        composeRule.onNodeWithText("0.12.3-beta.1").assertIsDisplayed()
        composeRule.onNodeWithText("版本").performClick()

        assertEquals(1, checks)
    }

    @Test
    fun `发现新版本时版本行给出新版本号`() {
        setHeader(
            UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.AVAILABLE,
                manifest = MANIFEST,
            ),
        )

        composeRule.onNodeWithText("发现新版本 0.13.0-beta.1").assertExists()
    }

    @Test
    fun `跳过的版本在版本行标出来`() {
        setHeader(
            UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.AVAILABLE,
                manifest = MANIFEST,
                skipped = true,
            ),
        )

        composeRule.onNodeWithText("已跳过 0.13.0-beta.1").assertExists()
    }

    @Test
    fun `渠道还没有版本时版本行说明原因`() {
        setHeader(
            UpdateUiState(
                installedVersionName = "0.13.0-beta.1",
                rowStatus = UpdateRowStatus.NO_RELEASE,
            ),
        )

        composeRule.onNodeWithText("当前渠道还没有发布版本").assertExists()
    }

    @Test
    fun `更新渠道行显示当前渠道与默认提示并可点开`() {
        var clicks = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                UpdateChannelRow(
                    channel = UpdateChannel.BETA,
                    isDefault = true,
                    onClick = { clicks++ },
                )
            }
        }

        composeRule.onNodeWithText("更新渠道").assertIsDisplayed()
        composeRule.onNodeWithText("预览版").assertIsDisplayed()
        composeRule.onNodeWithText("正式版之外还包含 beta，可能不稳定 · 跟随当前安装包").assertExists()
        composeRule.onNodeWithText("更新渠道").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun `渠道行禁用时点不开`() {
        var clicks = 0
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                UpdateChannelRow(
                    channel = UpdateChannel.STABLE,
                    isDefault = false,
                    onClick = { clicks++ },
                    enabled = false,
                )
            }
        }

        composeRule.onNodeWithText("更新渠道").performClick()

        assertEquals(0, clicks)
    }

    @Test
    fun `渠道弹窗选择稳定版`() {
        var selected: UpdateChannel? = null
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                UpdateChannelDialog(
                    current = UpdateChannel.BETA,
                    onSelect = { selected = it },
                    onDismiss = {},
                )
            }
        }

        composeRule.onNodeWithText("稳定版").performClick()

        assertEquals(UpdateChannel.STABLE, selected)
    }

    @Test
    fun `检查失败时给出重试提示`() {
        setHeader(
            UpdateUiState(
                installedVersionName = "0.12.3-beta.1",
                rowStatus = UpdateRowStatus.FAILED,
            ),
        )

        composeRule.onNodeWithText("检查失败，点此重试").assertExists()
    }

    @Test
    fun `弹窗同时给出新版本号体积与更新日志`() {
        setDialog(UpdateUiState(installedVersionName = "0.12.3", manifest = MANIFEST))

        composeRule.onNodeWithText("发现新版本 0.13.0-beta.1").assertIsDisplayed()
        composeRule.onNodeWithText("安装包 4.8 MB").assertIsDisplayed()
        composeRule.onNodeWithText("这个版本更新了什么").assertIsDisplayed()
        composeRule.onNodeWithText("立即更新").assertIsDisplayed()
    }

    @Test
    fun `点立即更新把动作交给上层`() {
        var installs = 0
        setDialog(
            UpdateUiState(installedVersionName = "0.12.3", manifest = MANIFEST),
            onInstall = { installs++ },
        )

        composeRule.onNodeWithText("立即更新").performClick()

        assertEquals(1, installs)
    }

    @Test
    fun `下载中显示取消而不是重复安装`() {
        var cancels = 0
        setDialog(
            UpdateUiState(
                installedVersionName = "0.12.3",
                manifest = MANIFEST,
                installState = UpdateInstallState.Downloading(2_400_000, 5_012_098),
            ),
            onCancel = { cancels++ },
        )

        composeRule.onNodeWithText("取消下载").performClick()

        assertEquals(1, cancels)
    }

    @Test
    fun `已交给安装器后只剩知道了`() {
        var dismissed = 0
        setDialog(
            UpdateUiState(
                installedVersionName = "0.12.3",
                manifest = MANIFEST,
                installState = UpdateInstallState.HandedToInstaller,
            ),
            onDismiss = { dismissed++ },
        )

        composeRule.onNodeWithText("知道了").assertIsDisplayed()
        composeRule.onNodeWithText("知道了").performClick()

        assertEquals(1, dismissed)
    }

    @Test
    fun `需要授权时给出开启入口`() {
        var opened = 0
        setDialog(
            UpdateUiState(
                installedVersionName = "0.12.3",
                manifest = MANIFEST,
                installState = UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION),
            ),
            onOpenPermission = { opened++ },
        )

        composeRule.onNodeWithText("去开启").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun `校验失败给失败原因且仍可重试`() {
        setDialog(
            UpdateUiState(
                installedVersionName = "0.12.3",
                manifest = MANIFEST,
                installState = UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.SHA256),
            ),
        )

        composeRule.onNodeWithText("安装包校验失败，已删除，请重新下载").assertExists()
        composeRule.onNodeWithText("立即更新").assertExists()
    }

    @Test
    fun `深色与小屏都能渲染`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                UpdateHeader(
                    state = UpdateUiState(
                        installedVersionName = "0.12.3-beta.1",
                        rowStatus = UpdateRowStatus.AVAILABLE,
                        manifest = MANIFEST,
                    ),
                    onCheck = {},
                )
            }
        }
        composeRule.onNodeWithText("版本").assertExists()
    }

    private fun setHeader(state: UpdateUiState, onCheck: () -> Unit = {}) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                UpdateHeader(state = state, onCheck = onCheck)
            }
        }
    }

    private fun setDialog(
        state: UpdateUiState,
        onInstall: () -> Unit = {},
        onCancel: () -> Unit = {},
        onOpenPermission: () -> Unit = {},
        onDismiss: () -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                UpdatePromptDialog(
                    state = state,
                    onInstall = onInstall,
                    onCancel = onCancel,
                    onOpenPermission = onOpenPermission,
                    onOpenBrowser = {},
                    onOpenReleaseNotes = {},
                    onSkip = {},
                    onDismiss = onDismiss,
                )
            }
        }
    }

    private companion object {
        val MANIFEST = UpdateManifest(
            versionCode = 33,
            versionName = "0.13.0-beta.1",
            publishedAt = null,
            notes = "- 新增应用内更新",
            notesUrl = null,
            apkUrl = "https://example.com/zhanbu.apk",
            sizeBytes = 5_012_098L,
            sha256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786",
        )
    }
}
