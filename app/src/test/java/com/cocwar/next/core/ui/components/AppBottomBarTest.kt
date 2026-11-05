package com.cocwar.next.core.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 底部导航渲染与交互（UI-DESIGN-SPEC 6.1 / 6.2 / 10.1）。
 *
 * 覆盖：四项文案、当前项不重复回调、点击其它项回调正确、浅/深主题、320dp 不溢出。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class AppBottomBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `shows four destinations with labels`() {
        setContent(selected = AppBottomNavDestination.HOME)

        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("战争").assertIsDisplayed()
        composeRule.onNodeWithText("成员").assertIsDisplayed()
        composeRule.onNodeWithText("更多").assertIsDisplayed()
    }

    @Test
    fun `clicking another destination reports it once`() {
        val selected = mutableListOf<AppBottomNavDestination>()
        setContent(selected = AppBottomNavDestination.HOME, onSelect = { selected += it })

        composeRule.onNodeWithText("战争").performClick()

        assertEquals(listOf(AppBottomNavDestination.WARS), selected)
    }

    @Test
    fun `clicking current destination does not re-navigate`() {
        val selected = mutableListOf<AppBottomNavDestination>()
        setContent(selected = AppBottomNavDestination.MEMBERS, onSelect = { selected += it })

        composeRule.onNodeWithText("成员").performClick()

        assertEquals(emptyList<AppBottomNavDestination>(), selected)
    }

    @Test
    fun `renders in dark theme`() {
        setContent(selected = AppBottomNavDestination.MORE, darkTheme = true)

        composeRule.onNodeWithText("更多").assertIsDisplayed()
        composeRule.onNodeWithText("首页").assertExists()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `renders on a 320dp wide screen`() {
        setContent(selected = AppBottomNavDestination.HOME)

        composeRule.onNodeWithText("首页").assertIsDisplayed()
        composeRule.onNodeWithText("更多").assertIsDisplayed()
    }

    private fun setContent(
        selected: AppBottomNavDestination,
        darkTheme: Boolean = false,
        onSelect: (AppBottomNavDestination) -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                AppBottomBar(selected = selected, onSelect = onSelect)
            }
        }
    }
}
