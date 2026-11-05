package com.cocwar.next.feature.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.storage.StorageInfo
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 数据管理概览的「本机占用」区块（PRD FR-8.7）：
 * 数据库/备份/截图三项 + 明确说明「截图原图不在备份 ZIP 内」；浅/深/320dp 可渲染。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DataManagementStorageInfoUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val storageInfo = StorageInfo(
        databaseBytes = 2L * 1024 * 1024,
        backupBytes = 3L * 1024 * 1024,
        screenshotBytes = 4L * 1024 * 1024,
    )

    @Test
    fun `overview shows three storage rows and screenshot exclusion note`() {
        render()

        composeRule.onNodeWithText("本机占用").assertIsDisplayed()
        composeRule.onNodeWithText("数据库").assertExists()
        composeRule.onNodeWithText("2.0 MB").assertExists()
        composeRule.onNodeWithText("备份文件").assertExists()
        composeRule.onNodeWithText("3.0 MB").assertExists()
        composeRule.onNodeWithText("截图图库").assertExists()
        composeRule.onNodeWithText("4.0 MB").assertExists()
        composeRule.onNodeWithText("截图原图不在备份 ZIP 内（ZIP 只含数据库与花名册文本）")
            .assertExists()
    }

    @Test
    fun `storage block renders in dark theme`() {
        render(darkTheme = true)

        composeRule.onNodeWithText("本机占用").assertExists()
        composeRule.onNodeWithText("2.0 MB").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `storage block renders on 320dp small screen`() {
        render()

        composeRule.onNodeWithText("本机占用").assertExists()
        composeRule.onNodeWithText("4.0 MB").assertExists()
    }

    private fun render(darkTheme: Boolean = false) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                DataManagementContent(
                    uiState = DataManagementUiState(
                        page = BackupPage.Overview,
                        lastExport = BackupState(lastExportAt = null, lastExportHash = null),
                        localEventCount = 12,
                        storageInfo = storageInfo,
                    ),
                    actions = DataManagementActions(),
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
    }
}
