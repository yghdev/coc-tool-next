package com.cocwar.next.feature.eventdetail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 详情页单场 CSV 导出的界面测试（FR-3.6）：
 * - 「导出 CSV」入口存在且点击后把 CSV 写入剪贴板；
 * - Snackbar 提示复制行数；失败时提示错误且不写剪贴板；
 * - 浅色/深色/320dp 均可渲染（不横向溢出）。
 *
 * 剪贴板用 [FakeClipboardManager] 注入，避免 Robolectric 真实剪贴板差异。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp")
class EventDetailCsvExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `export copies csv to clipboard and shows copied snackbar`() {
        val environment = TestEnvironment()
        val clipboard = FakeClipboardManager()
        launch(environment, clipboard = clipboard)

        revealExportButton()
        composeRule.onNodeWithText("导出 CSV").performClick()

        composeRule.waitUntil(TIMEOUT_MILLIS) { clipboard.copiedText != null }
        assertEquals(expectedSingleCsv(), clipboard.copiedText!!.text)

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText("已复制 2 行 CSV 到剪贴板").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("已复制 2 行 CSV 到剪贴板").assertIsDisplayed()
    }

    @Test
    fun `missing event shows error snackbar and keeps clipboard untouched`() {
        val environment = TestEnvironment(csvEvents = emptyMap())
        val clipboard = FakeClipboardManager()
        launch(environment, clipboard = clipboard)

        revealExportButton()
        composeRule.onNodeWithText("导出 CSV").performClick()

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText("战报不存在，无法导出").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("战报不存在，无法导出").assertIsDisplayed()
        assertNull(clipboard.copiedText)
    }

    @Test
    fun `export button renders in dark theme`() {
        launch(TestEnvironment(), darkTheme = true)

        revealExportButton()
        composeRule.onNodeWithText("导出 CSV").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [35], qualifiers = "w320dp-h891dp")
    fun `export button renders on 320dp small screen`() {
        launch(TestEnvironment())

        revealExportButton()
        composeRule.onNodeWithText("导出 CSV").assertIsDisplayed()
    }

    /** 详情是 LazyColumn：先等首屏内容出现，再滚动到「导出 CSV」入口（320dp 小屏尤其需要）。 */
    private fun revealExportButton() {
        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodesWithText("总星数").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("导出 CSV"))
        composeRule.onNodeWithText("导出 CSV").assertExists()
    }

    private fun launch(
        environment: TestEnvironment,
        darkTheme: Boolean = false,
        clipboard: FakeClipboardManager = FakeClipboardManager(),
    ) {
        composeRule.setContent {
            CocWarToolTheme(darkTheme = darkTheme) {
                CompositionLocalProvider(LocalClipboardManager provides clipboard) {
                    EventDetailScreen(
                        eventId = EVENT_ID,
                        onNavigateBack = {},
                        viewModel = environment.viewModel,
                    )
                }
            }
        }
    }

    /** 手算期望（FR-8.4）：1 场部落战、1 名 rank1 首领，第 1 刀 100% 打对手 1，第 2 刀未打。 */
    private fun expectedSingleCsv(): String = buildString {
        appendLine(CSV_HEADER)
        appendLine("0261101,部落战,2026-11-04 18:30,余味,1,首领,3,100,0,1,")
    }

    private class FakeClipboardManager : ClipboardManager {

        var copiedText: AnnotatedString? = null

        override fun setText(annotatedString: AnnotatedString) {
            copiedText = annotatedString
        }

        override fun getText(): AnnotatedString? = copiedText

        override fun hasText(): Boolean = copiedText != null
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
        const val CSV_HEADER =
            "事件名称,类型,时间,成员名,排名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    }
}
