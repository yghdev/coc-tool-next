package com.cocwar.next.feature.roster.cloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterBatchParser
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.FakeCloudOcrService
import com.cocwar.next.feature.imports.cloud.testCloudProfile
import com.cocwar.next.feature.imports.cloud.cloudPortraitBitmap
import com.cocwar.next.feature.imports.cloud.cloudTableBitmap
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 花名册截图 → roster CSV 成功路径（M4 收尾）：
 * 复用 imports.cloud 的图片管线/裁剪（本测试验证复用行为：裁剪开关、竖屏回退、压缩参数），
 * 提示词走 ROSTER 任务，响应解析成 `名字,职位` CSV 且能被真 RosterBatchParser 读回。
 *
 * 失败分类见 [CloudRosterImporterFailureTest]。
 */
@RunWith(AndroidJUnit4::class)
class CloudRosterScreenshotImporterTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private lateinit var rosterRepository: FakeRosterRepository
    private lateinit var ocrService: FakeCloudOcrService

    private val profile = testCloudProfile()

    @Before
    fun setUp() {
        rosterRepository = cloudRosterTestRoster()
        ocrService = FakeCloudOcrService()
        ocrService.response = CloudResult.Success(
            CloudOcrResponse(text = VALID_ROSTER_JSON, elapsedMs = 30),
        )
    }

    @Test
    fun `autoCrop 开启时表格截图先裁剪再压缩`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        assertEquals(1, ocrService.recognizeCalls)
        assertTrue("裁剪后宽度应小于 800", harness.compressor.recordedWidths.single() < 800)
    }

    @Test
    fun `autoCrop 关闭时整图压缩`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(autoCrop = false))

        assertEquals(800, harness.compressor.recordedWidths.single())
        assertEquals(400, harness.compressor.recordedHeights.single())
    }

    @Test
    fun `竖屏花名册截图回退整图`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudPortraitBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(autoCrop = true))

        assertEquals(400, harness.compressor.recordedWidths.single())
        assertEquals(800, harness.compressor.recordedHeights.single())
    }

    @Test
    fun `压缩使用 profile 的图片长边与质量`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        assertEquals(profile.imageMaxSide, harness.compressor.recordedSides.single())
        assertEquals(profile.imageQuality, harness.compressor.recordedQualities.single())
    }

    @Test
    fun `提示词走 ROSTER 任务并注入在册名单`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        val prompt = ocrService.lastPrompt!!
        assertTrue("应注入在册名字", prompt.contains("余味"))
        assertTrue("花名册提示词应包含输出契约 members", prompt.contains("members"))
        assertEquals(1, ocrService.lastImages.size)
    }

    @Test
    fun `关闭名单注入时提示词不包含在册名字`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(includeRoster = false))

        assertFalse(ocrService.lastPrompt!!.contains("余味"))
    }

    @Test
    fun `多张截图都会上传并计入提示词张数`() = runTest {
        val harness = cloudRosterHarness(
            context,
            rosterRepository,
            ocrService,
            cloudTableBitmap(),
            cloudTableBitmap(),
        )

        harness.recognize()

        assertEquals(2, ocrService.lastImages.size)
        assertTrue(ocrService.lastPrompt!!.contains("2"))
    }

    @Test
    fun `识别 JSON 转成可被 RosterBatchParser 读回的 CSV`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertTrue(outcome is CloudImportOutcome.Success)
        val csv = (outcome as CloudImportOutcome.Success).csv
        val parsed = RosterBatchParser.parse(csv)
        assertTrue("花名册 CSV 不应有解析错误", parsed.errors.isEmpty())
        assertEquals(3, parsed.entries.size)
        assertEquals("余味", parsed.entries[0].name)
        assertEquals(Role.LEADER, parsed.entries[0].role)
        assertEquals(Role.ELDER, parsed.entries[1].role)
        assertEquals(Role.MEMBER, parsed.entries[2].role)
    }

    @Test
    fun `裁剪与上传阶段都会回调`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        assertEquals(
            listOf(CloudImportPhase.DECODING, CloudImportPhase.CROPPING, CloudImportPhase.UPLOADING),
            harness.phases,
        )
        assertNotNull(ocrService.lastProfile)
    }
}
