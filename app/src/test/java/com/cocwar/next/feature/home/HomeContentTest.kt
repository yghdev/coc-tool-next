package com.cocwar.next.feature.home

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.domain.model.StoredDataSummary
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 首页 Compose 渲染冒烟测试（任务书第十节「Compose 首页可以正常显示」）。
 *
 * 用 Robolectric 在 JVM 上真实组合 Compose 树，验证：
 * - 空库时显示中性空态「还没有战报」，不是错误态；
 * - 设置入口存在且有无障碍描述；
 * - 非空库时显示三个真实计数。
 *
 * 这不是端到端 UI 测试（M1 再补导入→列表→详情的 Compose 测试），
 * 但可以把「首页能渲染」从人工验收前移到 CI。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class HomeContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `空库显示中性空态而不是错误态`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                HomeContent(
                    state = HomeUiState.Loaded(StoredDataSummary(0, 0, 0)),
                    onOpenSettings = {},
                    onOpenEventList = {},
                    onOpenImport = {},
                    onOpenStats = {},
                    onOpenRoster = {},
                )
            }
        }

        composeRule.onNodeWithText("还没有战报").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("设置").assertIsDisplayed()
    }

    @Test
    fun `非空库显示三个真实计数`() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                HomeContent(
                    state = HomeUiState.Loaded(
                        StoredDataSummary(warEventCount = 12, memberCount = 41, rosterCount = 38),
                    ),
                    onOpenSettings = {},
                    onOpenEventList = {},
                    onOpenImport = {},
                    onOpenStats = {},
                    onOpenRoster = {},
                )
            }
        }

        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithText("41").assertIsDisplayed()
        composeRule.onNodeWithText("38").assertIsDisplayed()
    }
}
