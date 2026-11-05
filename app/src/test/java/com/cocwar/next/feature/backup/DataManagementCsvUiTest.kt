package com.cocwar.next.feature.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.export.BackupReminder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 数据管理概览 M5 渲染测试（Robolectric）：
 * 14 天提醒黄条（浅/深/无）、导出 CSV 按钮与进行中文案、320dp 小屏。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h1600dp")
class DataManagementCsvUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `never exported reminder and csv button render in light theme`() {
        render(
            state = overviewState(
                reminder = BackupReminder(
                    kind = BackupReminder.Kind.NEVER_EXPORTED,
                    daysSinceExport = null,
                    dataChanged = true,
                ),
            ),
            darkTheme = false,
        )

        composeRule.onNodeWithText("建议尽快导出备份").assertIsDisplayed()
        composeRule.onNodeWithText("CSV 只是给 Excel 看的表格", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("导出备份").assertIsDisplayed()
        composeRule.onNodeWithText("导出 CSV（全部）").assertIsDisplayed()
    }

    @Test
    fun `stale reminder shows days in dark theme`() {
        render(
            state = overviewState(
                reminder = BackupReminder(
                    kind = BackupReminder.Kind.STALE_AND_CHANGED,
                    daysSinceExport = 15L,
                    dataChanged = true,
                ),
            ),
            darkTheme = true,
        )

        composeRule.onNodeWithText("距上次备份 15 天，且有新数据").assertIsDisplayed()
        composeRule.onNodeWithText("导出 CSV（全部）").assertIsDisplayed()
    }

    @Test
    fun `no banner without reminder but csv export stays available`() {
        render(state = overviewState(reminder = null), darkTheme = false)

        composeRule.onNodeWithText("建议尽快导出备份").assertDoesNotExist()
        composeRule.onNodeWithText("导出 CSV（全部）").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h1600dp")
    fun `csv export progress renders on a 320dp wide screen`() {
        render(
            state = overviewState(reminder = null, csvExportInProgress = true),
            darkTheme = false,
        )

        composeRule.onNodeWithText("导出 CSV（全部）").assertIsDisplayed()
        composeRule.onNodeWithText("正在导出 CSV…").assertIsDisplayed()
    }

    private fun overviewState(
        reminder: BackupReminder?,
        csvExportInProgress: Boolean = false,
    ): DataManagementUiState = DataManagementUiState(
        page = BackupPage.Overview,
        lastExport = BackupState(lastExportAt = null, lastExportHash = null),
        localEventCount = 3,
        reminder = reminder,
        csvExportInProgress = csvExportInProgress,
    )

    private fun render(state: DataManagementUiState, darkTheme: Boolean) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                DataManagementContent(
                    uiState = state,
                    actions = DataManagementActions(),
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
    }
}
