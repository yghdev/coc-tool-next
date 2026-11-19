package com.cocwar.next.feature.dataoverview

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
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
 * 数据概览渲染冒烟测试（v3.3 由 HomeContentTest 迁入）。
 *
 * 锁两件事：空库走中性空态、非空库显示三个真实计数。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class DataOverviewContentTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun 空库显示中性空态而不是错误态() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.LIGHT) {
                DataOverviewContent(
                    state = DataOverviewUiState.Loaded(StoredDataSummary(0, 0, 0)),
                    onNavigateBack = null,
                )
            }
        }

        composeRule.onNodeWithText("还没有战报").assertIsDisplayed()
    }

    @Test
    fun 非空库显示三个真实计数() {
        composeRule.setContent {
            CocWarToolTheme(themeMode = ThemeMode.DARK) {
                DataOverviewContent(
                    state = DataOverviewUiState.Loaded(
                        StoredDataSummary(warEventCount = 12, memberCount = 41, rosterCount = 38),
                    ),
                    onNavigateBack = null,
                )
            }
        }

        composeRule.onNodeWithText("12").assertIsDisplayed()
        composeRule.onNodeWithText("41").assertIsDisplayed()
        composeRule.onNodeWithText("38").assertIsDisplayed()
    }
}
