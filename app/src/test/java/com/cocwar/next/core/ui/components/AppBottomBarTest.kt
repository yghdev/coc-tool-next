package com.cocwar.next.core.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 5 槽底部导航渲染、交互与无障碍语义（UI-DESIGN-SPEC v2.0 §6.1 / §6.2 / §10）。
 *
 * 覆盖：
 * 1. 五个槽位文案（首页 / 战报 / 导入 / 成员 / 更多）都在；
 * 2. 点击其它 tab 只回调一次；
 * 3. 点击当前 tab 不重复回调；
 * 4. 点击中心「导入」只触发 onImport、不改选中态；
 * 5. 深色主题可渲染；
 * 6. 320dp 宽度下 5 项都在屏幕内（不横向溢出）。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class AppBottomBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `五个槽位文案全部显示`() {
        setContent()

        FIVE_LABELS.forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
    }

    @Test
    fun `选中项暴露选中语义`() {
        setContent(selected = AppBottomNavDestination.WARS)

        composeRule.onNodeWithText("战报").assertIsSelected()
        composeRule.onNodeWithText("首页").assertIsNotSelected()
        composeRule.onNodeWithText("成员").assertIsNotSelected()
        composeRule.onNodeWithText("更多").assertIsNotSelected()
    }

    @Test
    fun `点击其它 tab 只回调一次`() {
        val selections = mutableListOf<AppBottomNavDestination>()
        setContent(selected = AppBottomNavDestination.HOME, onSelect = { selections += it })

        composeRule.onNodeWithText("战报").performClick()

        assertEquals(listOf(AppBottomNavDestination.WARS), selections)
    }

    @Test
    fun `点击当前 tab 不重复回调`() {
        val selections = mutableListOf<AppBottomNavDestination>()
        setContent(selected = AppBottomNavDestination.MEMBERS, onSelect = { selections += it })

        composeRule.onNodeWithText("成员").performClick()

        assertEquals(emptyList<AppBottomNavDestination>(), selections)
    }

    @Test
    fun `点击中心导入只触发 onImport 且不改变选中`() {
        var importClicks = 0
        val selections = mutableListOf<AppBottomNavDestination>()
        setContent(
            selected = AppBottomNavDestination.HOME,
            onSelect = { selections += it },
            onImport = { importClicks++ },
        )

        // 无障碍描述来自 nav_import_description，而不是把「导入」硬编码进组件。
        composeRule.onNodeWithContentDescription("导入战报").performClick()

        assertEquals(1, importClicks)
        assertEquals(emptyList<AppBottomNavDestination>(), selections)
        composeRule.onNodeWithText("首页").assertIsSelected()
    }

    @Test
    fun `深色主题可渲染`() {
        setContent(selected = AppBottomNavDestination.MORE, darkTheme = true)

        FIVE_LABELS.forEach { label ->
            composeRule.onNodeWithText(label).assertIsDisplayed()
        }
        composeRule.onNodeWithText("更多").assertIsSelected()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `320dp 宽度下五项都在屏幕内`() {
        setContent(selected = AppBottomNavDestination.HOME)

        // boundsInRoot 是像素 Rect（Float），直接与根节点 bounds 比较，不混用 Dp。
        val rootBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        FIVE_LABELS.forEach { label ->
            val bounds = composeRule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
            assertTrue(
                "$label 左侧溢出屏幕：${bounds.left} < ${rootBounds.left}",
                bounds.left >= rootBounds.left - 0.5f,
            )
            assertTrue(
                "$label 右侧溢出屏幕：${bounds.right} > ${rootBounds.right}",
                bounds.right <= rootBounds.right + 0.5f,
            )
        }
    }

    private fun setContent(
        selected: AppBottomNavDestination = AppBottomNavDestination.HOME,
        darkTheme: Boolean = false,
        onSelect: (AppBottomNavDestination) -> Unit = {},
        onImport: () -> Unit = {},
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                AppBottomBar(
                    selected = selected,
                    onSelect = onSelect,
                    onImport = onImport,
                )
            }
        }
    }

    private companion object {
        /** 槽位顺序：首页 / 战报 / 导入 / 成员 / 更多。 */
        val FIVE_LABELS = listOf("首页", "战报", "导入", "成员", "更多")
    }
}
