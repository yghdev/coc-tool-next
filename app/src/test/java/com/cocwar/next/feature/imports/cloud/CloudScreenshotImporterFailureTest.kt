package com.cocwar.next.feature.imports.cloud

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.imports.FakeRosterRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 云端截图通道的失败分类（M4）：
 * 空选择 / 超过 9 张 / 图片无法解码 / 无 Key / 网络失败 / 非法 JSON / 空 rows。
 *
 * 成功路径见 [CloudScreenshotImporterTest]。
 */
@RunWith(AndroidJUnit4::class)
class CloudScreenshotImporterFailureTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private lateinit var rosterRepository: FakeRosterRepository
    private lateinit var ocrService: FakeCloudOcrService

    private val profile = testCloudProfile()

    @Before
    fun setUp() {
        rosterRepository = cloudTestRoster()
        ocrService = FakeCloudOcrService()
    }

    @Test
    fun `空选择返回空选择错误且不调用服务`() = runTest {
        val harness = cloudHarness(context, rosterRepository, ocrService)

        val outcome = harness.importer.recognize(
            uris = emptyList(),
            type = WarType.WAR,
            profile = profile,
            promptSettings = CloudPromptSettings(),
            onPhase = harness::recordPhase,
        )

        assertEquals(
            CloudImportErrorKind.EMPTY_SELECTION,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
        assertEquals(0, ocrService.recognizeCalls)
    }

    @Test
    fun `超过 9 张截图返回上限错误`() = runTest {
        val bitmaps = List(MAX_CLOUD_IMAGES + 1) { cloudTableBitmap() }
        val harness = cloudHarness(context, rosterRepository, ocrService, *bitmaps.toTypedArray())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.TOO_MANY_IMAGES,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
        assertEquals(0, ocrService.recognizeCalls)
    }

    @Test
    fun `图片无法解码时返回图片错误`() = runTest {
        // 空 Map：所有 Uri 都解码失败。
        val importer = CloudScreenshotImporter(context, rosterRepository, ocrService)
        importer.imageSource = FakeCloudImageSource(emptyMap())
        importer.imageCompressor = RecordingCloudImageCompressor()

        val outcome = importer.recognize(
            uris = listOf(Uri.parse("content://test/missing")),
            type = WarType.WAR,
            profile = profile,
            promptSettings = CloudPromptSettings(),
            onPhase = {},
        )

        assertEquals(
            CloudImportErrorKind.IMAGE_UNREADABLE,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
        assertEquals(0, ocrService.recognizeCalls)
    }

    @Test
    fun `无 Key 的云错误映射为需要设置`() = runTest {
        ocrService.response = CloudResult.Failure(
            CloudError(kind = CloudErrorKind.NO_API_KEY, message = "缺少 Key"),
        )
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        val error = (outcome as CloudImportOutcome.Failure).error
        assertEquals(CloudImportErrorKind.NO_API_KEY, error.kind)
        assertTrue(error.needsSettings)
    }

    @Test
    fun `网络错误映射为网络失败`() = runTest {
        ocrService.response = CloudResult.Failure(
            CloudError(kind = CloudErrorKind.NETWORK, message = "连接超时"),
        )
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.NETWORK,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
    }

    @Test
    fun `非法 JSON 返回解析失败`() = runTest {
        ocrService.response = CloudResult.Success(
            CloudOcrResponse(text = "这不是 JSON", elapsedMs = 1),
        )
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.PARSE_FAILED,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
    }

    @Test
    fun `空 rows 被解析器按解析失败处理`() = runTest {
        ocrService.response = CloudResult.Success(
            CloudOcrResponse(text = """{"rows":[]}""", elapsedMs = 1),
        )
        val harness = cloudHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        val error = (outcome as CloudImportOutcome.Failure).error
        assertEquals(CloudImportErrorKind.PARSE_FAILED, error.kind)
        assertNotNull(error.detail)
    }
}
