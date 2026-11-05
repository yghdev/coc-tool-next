package com.cocwar.next.feature.imports.cloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.imports.parse.CsvImportParser
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.imports.FakeRosterRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 云端截图 → CSV 成功路径（M4）：裁剪开关、竖屏回退、压缩参数、
 * 提示词注入在册名单、响应 JSON → CSV（且能被真 CsvImportParser 读回）。
 *
 * 失败分类见 [CloudScreenshotImporterFailureTest]。
 */
@RunWith(AndroidJUnit4::class)
class CloudScreenshotImporterTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private lateinit var rosterRepository: FakeRosterRepository
    private lateinit var ocrService: FakeCloudOcrService

    private val profile = testCloudProfile()

    @Before
    fun setUp() {
        rosterRepository = cloudTestRoster()
        ocrService = FakeCloudOcrService()
    }

    // ------------------------------------------------------------------
    // 裁剪 / 压缩
    // ------------------------------------------------------------------

    @Test
    fun `autoCrop 开启时表格截图先裁剪再压缩`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        val width = harness.compressor.recordedWidths.single()
        val height = harness.compressor.recordedHeights.single()
        assertTrue("裁剪后宽度应小于原图 800：$width", width < 800)
        assertTrue("裁剪后高度应不超过原图 400：$height", height <= 400)
        assertTrue("裁剪后仍应保留表格主体：$width", width > 800 * 30 / 100)
    }

    @Test
    fun `autoCrop 关闭时整图压缩不裁剪`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(autoCrop = false))

        assertEquals(800, harness.compressor.recordedWidths.single())
        assertEquals(400, harness.compressor.recordedHeights.single())
    }

    @Test
    fun `竖屏截图回退整图`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudPortraitBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(autoCrop = true))

        assertEquals(400, harness.compressor.recordedWidths.single())
        assertEquals(800, harness.compressor.recordedHeights.single())
    }

    @Test
    fun `压缩使用 profile 的图片长边与质量`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        assertEquals(profile.imageMaxSide, harness.compressor.recordedSides.single())
        assertEquals(profile.imageQuality, harness.compressor.recordedQualities.single())
    }

    @Test
    fun `等比例缩放尺寸规则`() {
        assertEquals(1400 to 700, scaledSize(width = 4000, height = 2000, maxSide = 1400))
        assertEquals(250 to 500, scaledSize(width = 1000, height = 2000, maxSide = 500))
        assertEquals(800 to 400, scaledSize(width = 800, height = 400, maxSide = 1400))
    }

    // ------------------------------------------------------------------
    // 提示词
    // ------------------------------------------------------------------

    @Test
    fun `提示词注入在册名单并带上截图张数`() = runTest {
        val harness = cloudHarness(
            context,
            rosterRepository,
            ocrService,
            cloudTableBitmap(),
            cloudTableBitmap(),
        )

        harness.recognize()

        val prompt = ocrService.lastPrompt!!
        assertTrue("提示词应包含在册名字", prompt.contains("余味"))
        assertTrue("提示词应包含阿强", prompt.contains("阿强"))
        assertTrue("应注入 2 张截图", prompt.contains("2"))
        assertEquals(2, ocrService.lastImages.size)
        assertTrue(ocrService.lastImages.all { it.bytes.isNotEmpty() })
    }

    @Test
    fun `关闭名单注入时提示词不包含在册名字`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize(promptSettings = CloudPromptSettings(includeRoster = false))

        val prompt = ocrService.lastPrompt!!
        assertFalse("关闭注入后不应出现成员名字", prompt.contains("余味"))
    }

    // ------------------------------------------------------------------
    // 响应 → CSV
    // ------------------------------------------------------------------

    @Test
    fun `识别 JSON 转成可被现有解析器读回的 CSV`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertTrue(outcome is CloudImportOutcome.Success)
        val csv = (outcome as CloudImportOutcome.Success).csv
        val parsed = CsvImportParser.parse(csv, WarType.WAR, CLOUD_TEST_NOW)
        assertNotNull(parsed.draft)
        val draft = parsed.draft!!
        assertEquals(2, draft.rows.size)
        assertEquals("余味", draft.rows[0].rawName)
        assertEquals(5, draft.rows[0].totalStars)
        assertEquals(2, draft.rows[0].attacks.size)
        assertEquals(100, draft.rows[0].attacks[0].destruction)
        assertEquals(1, draft.rows[0].attacks[0].opponentRank)
        assertEquals("阿强", draft.rows[1].rawName)
        assertEquals(0, draft.rows[1].attacks[1].destruction)
        assertNull(draft.rows[1].attacks[1].opponentRank)
    }

    @Test
    fun `联赛类型输出单刀 CSV`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize(type = WarType.LEAGUE)

        assertTrue(outcome is CloudImportOutcome.Success)
        val parsed = CsvImportParser.parse(
            (outcome as CloudImportOutcome.Success).csv,
            WarType.LEAGUE,
            CLOUD_TEST_NOW,
        )
        assertNotNull(parsed.draft)
        assertTrue(parsed.draft!!.rows.all { it.attacks.size == 1 })
    }

    // ------------------------------------------------------------------
    // 进度阶段
    // ------------------------------------------------------------------

    @Test
    fun `裁剪与上传阶段都会回调`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        harness.recognize()

        assertEquals(
            listOf(CloudImportPhase.DECODING, CloudImportPhase.CROPPING, CloudImportPhase.UPLOADING),
            harness.phases,
        )
    }
}
