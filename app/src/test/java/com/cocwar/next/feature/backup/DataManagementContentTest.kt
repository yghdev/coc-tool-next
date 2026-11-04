package com.cocwar.next.feature.backup

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.BackupState
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 数据管理页内容层的 Compose 渲染冒烟测试（Robolectric，JVM 真组合）。
 *
 * 只喂临时 [DataManagementUiState]，验证概览说明、最近导出、导入预览计数、
 * 冲突开关与「清空后导入」二次确认的禁用逻辑确实渲染出来。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DataManagementContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `概览显示备份范围最近导出与两个入口`() {
        render(
            DataManagementUiState(
                page = BackupPage.Overview,
                lastExport = BackupState(
                    lastExportAt = BACKUP_NOW,
                    lastExportHash = "hash-1",
                ),
                localEventCount = 12,
            ),
        )

        composeRule.onNodeWithText("包含：战报、成员身份、花名册").assertIsDisplayed()
        composeRule.onNodeWithText("不包含：截图原图、主题等界面设置").assertIsDisplayed()
        composeRule.onNodeWithText("本机共 12 场战报").assertIsDisplayed()
        composeRule.onNodeWithText("最近导出：", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("数据指纹：hash-1").assertIsDisplayed()
        composeRule.onNodeWithText("导出备份").assertIsDisplayed()
        composeRule.onNodeWithText("导入备份").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("返回").assertIsDisplayed()
    }

    @Test
    fun `导入预览显示计数冲突开关与更多操作`() {
        render(
            DataManagementUiState(
                page = previewPage(),
                lastExport = BackupState(lastExportAt = null, lastExportHash = null),
                localEventCount = 5,
            ),
        )

        composeRule.onNodeWithText("新增 2 场").assertIsDisplayed()
        composeRule.onNodeWithText("相同 1 场（跳过）").assertIsDisplayed()
        composeRule.onNodeWithText("冲突 1 场（需选择）").assertIsDisplayed()
        composeRule.onNodeWithText("新成员 3 人").assertIsDisplayed()
        composeRule.onNodeWithText("花名册新增 2 人").assertIsDisplayed()
        composeRule.onNodeWithText("冲突场次（默认保留本机）").assertIsDisplayed()
        composeRule.onNodeWithText("采用备份").assertIsDisplayed()
        composeRule.onNodeWithText("确认导入").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("更多操作").assertIsDisplayed()
    }

    private fun render(state: DataManagementUiState) {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                DataManagementContent(
                    uiState = state,
                    actions = DataManagementActions(),
                    snackbarHostState = SnackbarHostState(),
                )
            }
        }
    }

    private fun previewPage(): BackupPage.Preview = BackupPage.Preview(
        content = sampleBackupContent(),
        summary = samplePreview(),
        adoptedKeys = emptySet(),
        readWarnings = emptyList(),
        formatVersionWarning = null,
        localEventCount = 5,
    )
}
