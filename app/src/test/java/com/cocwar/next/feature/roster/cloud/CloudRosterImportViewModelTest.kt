package com.cocwar.next.feature.roster.cloud

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportErrorKind
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.FakeCloudConfigRepository
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 花名册云识别 ViewModel 测试（M4 收尾）。
 *
 * 与战报云通道同构的隐私/安全约束：
 * - 无 active profile / 无 Key 时**不调用**识别服务，直接引导去设置；
 * - 上传前必须经过隐私确认；取消不上传；
 * - 重复点击不会重复上传；成功只发 roster CSV 给现有批量更新链路。
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class CloudRosterImportViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()

    private lateinit var configRepository: FakeCloudConfigRepository
    private lateinit var recognizer: FakeCloudRosterRecognizer
    private lateinit var rosterRepository: FakeRosterRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        configRepository = FakeCloudConfigRepository()
        recognizer = FakeCloudRosterRecognizer()
        rosterRepository = cloudRosterTestRoster()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): CloudRosterImportViewModel {
        val viewModel = CloudRosterImportViewModel(recognizer, configRepository, rosterRepository)
        viewModel.ioDispatcher = mainDispatcher
        return viewModel
    }

    private fun uris(count: Int = 1): List<Uri> =
        (1..count).map { Uri.parse("content://test/roster-$it") }

    @Test
    fun `没有 active profile 时引导去设置且不调用识别`() = runTest(mainDispatcher) {
        configRepository.activeProfileId = null

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        val error = (viewModel.state.value as CloudRosterImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_PROFILE, error.kind)
        assertTrue(error.needsSettings)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `没有保存 Key 时引导去设置且不调用识别`() = runTest(mainDispatcher) {
        configRepository.savedApiKeyIds = mutableSetOf()

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        val error = (viewModel.state.value as CloudRosterImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_API_KEY, error.kind)
        assertTrue(error.needsSettings)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `配置齐全时先进入隐私确认不立即上传`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(2))
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state is CloudRosterImportUiState.Confirming)
        val selection = (state as CloudRosterImportUiState.Confirming).selection
        assertEquals("profile-1", selection.profile.id)
        assertEquals("DeepSeek", selection.profile.name)
        assertEquals("deepseek-flash", selection.profile.model)
        assertEquals(2, selection.uris.size)
        assertEquals(2, selection.rosterNameCount)
        assertTrue(selection.promptSettings.autoCrop)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `关闭名单注入时隐私确认不展示名单数`() = runTest(mainDispatcher) {
        configRepository.promptSettings = CloudPromptSettings(includeRoster = false)

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        val selection = (viewModel.state.value as CloudRosterImportUiState.Confirming).selection
        assertEquals(0, selection.rosterNameCount)
    }

    @Test
    fun `隐私弹层取消后不调用识别`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        viewModel.onPrivacyCancelled()
        advanceUntilIdle()

        assertEquals(CloudRosterImportUiState.Idle, viewModel.state.value)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `确认后把 roster CSV 交给批量更新链路`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(2))
        advanceUntilIdle()

        viewModel.csv.test {
            viewModel.onPrivacyConfirmed()
            advanceUntilIdle()

            assertEquals(ROSTER_TEST_CSV, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(CloudRosterImportUiState.Idle, viewModel.state.value)
        assertEquals(1, recognizer.calls)
        assertEquals(2, recognizer.lastUris.size)
        assertEquals("profile-1", recognizer.lastProfile?.id)
        assertTrue(recognizer.lastSettings?.autoCrop == true)
        assertEquals(
            listOf(CloudImportPhase.DECODING, CloudImportPhase.UPLOADING),
            recognizer.phases,
        )
    }

    @Test
    fun `识别失败进入错误态且不发送 CSV`() = runTest(mainDispatcher) {
        recognizer.outcome = CloudImportOutcome.Failure(
            CloudImportError(CloudImportErrorKind.NETWORK),
        )
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        viewModel.csv.test {
            viewModel.onPrivacyConfirmed()
            advanceUntilIdle()

            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        val error = (viewModel.state.value as CloudRosterImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NETWORK, error.kind)
        assertFalse(error.needsSettings)
    }

    @Test
    fun `服务返回无 Key 时标记为需要设置`() = runTest(mainDispatcher) {
        recognizer.outcome = CloudImportOutcome.Failure(
            CloudImportError(CloudImportErrorKind.NO_API_KEY),
        )
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()
        viewModel.onPrivacyConfirmed()
        advanceUntilIdle()

        val error = (viewModel.state.value as CloudRosterImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_API_KEY, error.kind)
        assertTrue(error.needsSettings)
    }

    @Test
    fun `识别进行中重复点击不会重复上传`() = runTest(mainDispatcher) {
        val gate = CompletableDeferred<Unit>()
        recognizer.gate = gate
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()

        viewModel.onPrivacyConfirmed()
        advanceUntilIdle()
        assertTrue(viewModel.state.value is CloudRosterImportUiState.Preparing)

        viewModel.onPrivacyConfirmed()
        viewModel.onImagesSelected(uris(2))
        advanceUntilIdle()
        assertEquals(1, recognizer.calls)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, recognizer.calls)
        assertEquals(CloudRosterImportUiState.Idle, viewModel.state.value)
    }

    @Test
    fun `空选择与超过上限直接报错`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()

        viewModel.onImagesSelected(emptyList())
        advanceUntilIdle()
        assertEquals(
            CloudImportErrorKind.EMPTY_SELECTION,
            (viewModel.state.value as CloudRosterImportUiState.Error).error.kind,
        )

        viewModel.onErrorDismissed()
        viewModel.onImagesSelected(uris(MAX_CLOUD_IMAGES + 1))
        advanceUntilIdle()
        assertEquals(
            CloudImportErrorKind.TOO_MANY_IMAGES,
            (viewModel.state.value as CloudRosterImportUiState.Error).error.kind,
        )
        assertEquals(0, recognizer.calls)
        assertEquals(0, configRepository.hasApiKeyCalls)
    }

    @Test
    fun `错误提示可以关闭`() = runTest(mainDispatcher) {
        configRepository.activeProfileId = null
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris())
        advanceUntilIdle()
        assertTrue(viewModel.state.value is CloudRosterImportUiState.Error)

        viewModel.onErrorDismissed()
        advanceUntilIdle()

        assertEquals(CloudRosterImportUiState.Idle, viewModel.state.value)
    }
}
