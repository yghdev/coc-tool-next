package com.cocwar.next.feature.roster.cloud

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImportErrorKind
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.FakeCloudImageSource
import com.cocwar.next.feature.imports.cloud.FakeCloudOcrService
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import com.cocwar.next.feature.imports.cloud.RecordingCloudImageCompressor
import com.cocwar.next.feature.imports.cloud.cloudTableBitmap
import com.cocwar.next.feature.imports.cloud.testCloudProfile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 花名册截图云识别的失败分类（M4 收尾）：
 * 空选择 / 超过 9 张 / 图片无法解码 / 无 Key / 网络失败 / 非法 JSON / members 为空。
 *
 * 成功路径见 [CloudRosterScreenshotImporterTest]。
 */
@RunWith(AndroidJUnit4::class)
class CloudRosterImporterFailureTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private lateinit var rosterRepository: FakeRosterRepository
    private lateinit var ocrService: FakeCloudOcrService

    private val profile = testCloudProfile()

    @Before
    fun setUp() {
        rosterRepository = cloudRosterTestRoster()
        ocrService = FakeCloudOcrService()
    }

    @Test
    fun `空选择返回空选择错误且不调用服务`() = runTest {
        val harness = cloudRosterHarness(context, rosterRepository, ocrService)

        val outcome = harness.importer.recognize(
            uris = emptyList(),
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
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, *bitmaps.toTypedArray())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.TOO_MANY_IMAGES,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
        assertEquals(0, ocrService.recognizeCalls)
    }

    @Test
    fun `图片无法解码时返回图片错误`() = runTest {
        val importer = CloudRosterScreenshotImporter(context, rosterRepository, ocrService)
        importer.imageSource = FakeCloudImageSource(emptyMap())
        importer.imageCompressor = RecordingCloudImageCompressor()

        val outcome = importer.recognize(
            uris = listOf(Uri.parse("content://test/missing")),
            profile = profile,
            promptSettings = CloudPromptSettings(),
            onPhase = {},
        )

        assertEquals(
            CloudImportErrorKind.IMAGE_UNREADABLE,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
    }

    @Test
    fun `无 Key 的云错误映射为需要设置`() = runTest {
        ocrService.response = CloudResult.Failure(
            CloudError(kind = CloudErrorKind.NO_API_KEY, message = "缺少 Key"),
        )
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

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
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.NETWORK,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
    }

    @Test
    fun `非法 JSON 返回解析失败`() = runTest {
        ocrService.response = CloudResult.Success(CloudOcrResponse(text = "这不是 JSON", elapsedMs = 1))
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        assertEquals(
            CloudImportErrorKind.PARSE_FAILED,
            (outcome as CloudImportOutcome.Failure).error.kind,
        )
    }

    @Test
    fun `members 为空按解析失败处理`() = runTest {
        ocrService.response = CloudResult.Success(
            CloudOcrResponse(text = """{"members":[]}""", elapsedMs = 1),
        )
        val harness = cloudRosterHarness(context, rosterRepository, ocrService, cloudTableBitmap())

        val outcome = harness.recognize()

        val error = (outcome as CloudImportOutcome.Failure).error
        assertEquals(CloudImportErrorKind.PARSE_FAILED, error.kind)
        assertNotNull(error.detail)
    }
}
