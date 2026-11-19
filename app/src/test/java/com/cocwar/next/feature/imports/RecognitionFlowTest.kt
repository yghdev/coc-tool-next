package com.cocwar.next.feature.imports

import cococr.OcrRow
import cococr.WarScanResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「在 App 内识别」接入的验收测试（v3.5 FR-7）：
 * CSV 文本组装与「识别成功 → 回填输入框 → 切回 CSV 模式」的状态机。
 * 引擎内部的几何/解析/合并已由 ocr-kit 的九组对齐测试覆盖，这里只测 App 侧接线。
 */
class RecognitionFlowTest : ImportViewModelTestBase() {

    @Test
    fun buildWarCsvJoinsHeaderAndEscapesRfc4180() {
        val result = WarScanResult(
            rows = listOf(
                // 逗号 + 引号都要转义（成员名是 OCR 出来的，什么字符都可能出现）。
                listOf("Ada,\"x\"", "1", "6", "100", "50", "2", "3"),
                // 缺行占位：空名 + 全 -1 + 空 tgt。
                listOf("", "2", "-1", "-1", "-1", "", ""),
            ),
            merged = emptyList<OcrRow>(),
            frameDebug = emptyList(),
        )
        val csv = buildWarCsv(result)
        assertEquals(
            "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\r\n" +
                "\"Ada,\"\"x\"\"\",1,6,100,50,2,3\r\n" +
                ",2,-1,-1,-1,,\r\n",
            csv,
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun recognitionSuccessFillsCsvAndSwitchesToCsvMode() = runTest {
        val viewModel = createImportViewModel()
        viewModel.forceImportMode(ImportMode.SCREENSHOT)
        advanceUntilIdle()
        assertEquals(ImportMode.SCREENSHOT, viewModel.importMode.value)

        viewModel.onRecognitionFinished(RecognitionOutcome.Success(WAR_CSV + "\r\n"))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue("识别成功后应回到编辑态", state is ImportUiState.Editing)
        state as ImportUiState.Editing
        assertEquals(WAR_CSV + "\r\n", state.csvText)
        assertEquals(ImportNotice.Recognized, state.notice)
        assertEquals(ImportMode.CSV, viewModel.importMode.value)
    }
}
