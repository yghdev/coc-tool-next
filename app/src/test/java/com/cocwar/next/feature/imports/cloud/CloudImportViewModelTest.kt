package com.cocwar.next.feature.imports.cloud

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.rosterMember
import app.cash.turbine.test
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
 * 云端截图通道 ViewModel 测试（M4）。
 *
 * 重点验证 PRD M4 的隐私/安全约束：
 * - 没有 active profile 或没保存 Key 时**不调用**识别服务，直接引导去设置；
 * - 上传前必须经过隐私确认；取消不上传；
 * - 重复点击不会重复上传；成功只把 CSV 交给现有导入链路。
 */
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalCoroutinesApi::class)
class CloudImportViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()

    private lateinit var configRepository: FakeCloudConfigRepository
    private lateinit var recognizer: FakeCloudWarRecognizer
    private lateinit var rosterRepository: FakeRosterRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        configRepository = FakeCloudConfigRepository()
        recognizer = FakeCloudWarRecognizer()
        rosterRepository = FakeRosterRepository(
            roster = listOf(
                rosterMember(1, "余味", Role.LEADER),
                rosterMember(2, "阿强", Role.ELDER),
            ),
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): CloudImportViewModel {
        val viewModel = CloudImportViewModel(recognizer, configRepository, rosterRepository)
        viewModel.ioDispatcher = mainDispatcher
        return viewModel
    }

    private fun uris(count: Int = 1): List<Uri> =
        (1..count).map { Uri.parse("content://test/image-$it") }

    // ------------------------------------------------------------------
    // 配置预检：无配置/无 Key 不偷偷调用
    // ------------------------------------------------------------------

    @Test
    fun `没有 active profile 时引导去设置且不调用识别`() = runTest(mainDispatcher) {
        configRepository.activeProfileId = null

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state is CloudImportUiState.Error)
        val error = (state as CloudImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_PROFILE, error.kind)
        assertTrue(error.needsSettings)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `没有保存 Key 时引导去设置且不调用识别`() = runTest(mainDispatcher) {
        configRepository.savedApiKeyIds = mutableSetOf()

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        val error = (viewModel.state.value as CloudImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_API_KEY, error.kind)
        assertTrue(error.needsSettings)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `配置齐全时先进入隐私确认不立即上传`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state is CloudImportUiState.Confirming)
        val selection = (state as CloudImportUiState.Confirming).selection
        assertEquals("profile-1", selection.profile.id)
        assertEquals("DeepSeek", selection.profile.name)
        assertEquals("deepseek-flash", selection.profile.model)
        assertEquals(1, selection.uris.size)
        assertEquals(2, selection.rosterNameCount)
        assertTrue(selection.promptSettings.autoCrop)
        assertEquals(0, recognizer.calls)
    }

    @Test
    fun `关闭名单注入时隐私确认不展示名单数`() = runTest(mainDispatcher) {
        configRepository.promptSettings = CloudPromptSettings(includeRoster = false)

        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        val selection = (viewModel.state.value as CloudImportUiState.Confirming).selection
        assertEquals(0, selection.rosterNameCount)
    }

    @Test
    fun `隐私弹层取消后不调用识别`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        viewModel.onPrivacyCancelled()
        advanceUntilIdle()

        assertEquals(CloudImportUiState.Idle, viewModel.state.value)
        assertEquals(0, recognizer.calls)
    }

    // ------------------------------------------------------------------
    // 识别成功 / 失败
    // ------------------------------------------------------------------

    @Test
    fun `确认后把识别出的 CSV 交给原导入链路`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(2), WarType.LEAGUE)
        advanceUntilIdle()

        viewModel.csv.test {
            viewModel.onPrivacyConfirmed()
            advanceUntilIdle()

            assertEquals(CLOUD_TEST_CSV, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(CloudImportUiState.Idle, viewModel.state.value)
        assertEquals(1, recognizer.calls)
        assertEquals(2, recognizer.lastUris.size)
        assertEquals(WarType.LEAGUE, recognizer.lastType)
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
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        viewModel.csv.test {
            viewModel.onPrivacyConfirmed()
            advanceUntilIdle()

            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }

        val error = (viewModel.state.value as CloudImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NETWORK, error.kind)
        assertFalse(error.needsSettings)
    }

    @Test
    fun `服务返回无 Key 时标记为需要设置`() = runTest(mainDispatcher) {
        recognizer.outcome = CloudImportOutcome.Failure(
            CloudImportError(CloudImportErrorKind.NO_API_KEY),
        )
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()
        viewModel.onPrivacyConfirmed()
        advanceUntilIdle()

        val error = (viewModel.state.value as CloudImportUiState.Error).error
        assertEquals(CloudImportErrorKind.NO_API_KEY, error.kind)
        assertTrue(error.needsSettings)
    }

    // ------------------------------------------------------------------
    // 防抖与输入校验
    // ------------------------------------------------------------------

    @Test
    fun `识别进行中重复点击不会重复上传`() = runTest(mainDispatcher) {
        val gate = CompletableDeferred<Unit>()
        recognizer.gate = gate
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()

        viewModel.onPrivacyConfirmed()
        advanceUntilIdle()
        assertTrue(viewModel.state.value is CloudImportUiState.Preparing)

        // 识别进行中：再次确认 / 再选图都必须被忽略。
        viewModel.onPrivacyConfirmed()
        viewModel.onImagesSelected(uris(2), WarType.WAR)
        advanceUntilIdle()
        assertEquals(1, recognizer.calls)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, recognizer.calls)
        assertEquals(CloudImportUiState.Idle, viewModel.state.value)
    }

    @Test
    fun `空选择与超过上限直接报错`() = runTest(mainDispatcher) {
        val viewModel = createViewModel()

        viewModel.onImagesSelected(emptyList(), WarType.WAR)
        advanceUntilIdle()
        assertEquals(
            CloudImportErrorKind.EMPTY_SELECTION,
            (viewModel.state.value as CloudImportUiState.Error).error.kind,
        )

        viewModel.onErrorDismissed()
        viewModel.onImagesSelected(uris(MAX_CLOUD_IMAGES + 1), WarType.WAR)
        advanceUntilIdle()
        assertEquals(
            CloudImportErrorKind.TOO_MANY_IMAGES,
            (viewModel.state.value as CloudImportUiState.Error).error.kind,
        )
        assertEquals(0, recognizer.calls)
        assertEquals(0, configRepository.hasApiKeyCalls)
    }

    @Test
    fun `错误提示可以关闭`() = runTest(mainDispatcher) {
        configRepository.activeProfileId = null
        val viewModel = createViewModel()
        viewModel.onImagesSelected(uris(), WarType.WAR)
        advanceUntilIdle()
        assertTrue(viewModel.state.value is CloudImportUiState.Error)

        viewModel.onErrorDismissed()
        advanceUntilIdle()

        assertEquals(CloudImportUiState.Idle, viewModel.state.value)
    }
}
