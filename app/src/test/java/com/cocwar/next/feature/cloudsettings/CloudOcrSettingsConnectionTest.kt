package com.cocwar.next.feature.cloudsettings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.time.Duration.Companion.seconds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 云端 OCR 连接相关 VM 测试（M4）：模型发现 / 测试连接 / Key 只写 / 自定义思考强度。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudOcrSettingsConnectionTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `fetch models requires api key when none saved`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment(savedKeys = emptySet())

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startCreate()
            awaitContent { it.editor != null }
            environment.viewModel.onBaseUrlChange("https://api.deepseek.com/v1")
            environment.viewModel.fetchModels()
            val content = awaitContent { it.editor?.error == CloudSettingsError.ApiKeyRequired }
            assertEquals(CloudSettingsError.ApiKeyRequired, content.editor!!.error)
            assertTrue(environment.log.isEmpty())
            assertEquals(
                CloudSettingsMessage.ApiKeyRequired,
                (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `fetch models saves profile and key before calling service`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment(savedKeys = emptySet())

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startCreate()
            awaitContent { it.editor != null }
            environment.viewModel.onNameChange("My Provider")
            environment.viewModel.onBaseUrlChange("https://api.deepseek.com/v1")
            environment.viewModel.onModelChange("deepseek-vl2")
            environment.viewModel.onApiKeyInputChange("sk-secret-key")
            environment.viewModel.fetchModels()

            val content = awaitContent { it.modelDiscovery is ModelDiscoveryState.Success }
            val discovery = content.modelDiscovery as ModelDiscoveryState.Success
            assertEquals(listOf("DeepSeek VL2", "DeepSeek Chat"), discovery.models.map { it.displayName })
            assertEquals("", content.editor!!.apiKeyInput)
            assertTrue(content.editor!!.hasApiKey)

            val profileIndex = environment.log.indexOfFirst { it.startsWith("saveProfile:") }
            val keyIndex = environment.log.indexOfFirst { it.startsWith("saveKey:") }
            val fetchIndex = environment.log.indexOf("fetchModels")
            assertTrue(profileIndex in 0 until keyIndex)
            assertTrue(keyIndex < fetchIndex)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `discovered model declaration drives effort options`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onApiKeyInputChange("sk-secret-key")
            environment.viewModel.fetchModels()
            val content = awaitContent {
                it.modelDiscovery is ModelDiscoveryState.Success &&
                    (it.editor?.effortOptions as? EffortOptions.Available)?.declaredByModel == true
            }
            val options = content.editor!!.effortOptions as EffortOptions.Available
            assertEquals(listOf("low", "medium", "high"), options.levels)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `fetch models failure exposes failed state`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()
        val error = CloudError(CloudErrorKind.AUTH, "invalid api key")
        environment.ocrService.fetchResult = CloudResult.Failure(error)

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onApiKeyInputChange("sk-secret-key")
            environment.viewModel.fetchModels()
            val content = awaitContent { it.modelDiscovery is ModelDiscoveryState.Failed }
            assertEquals(
                "invalid api key",
                (content.modelDiscovery as ModelDiscoveryState.Failed).error.message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `fetch models uses saved key without re-entering it`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.fetchModels()
            val content = awaitContent { it.modelDiscovery is ModelDiscoveryState.Success }
            assertTrue(content.editor!!.apiKeyInput.isEmpty())
            assertEquals(listOf("saveProfile:${DEEPSEEK_PROFILE.id}", "fetchModels"), environment.log)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `probe saves profile and key then reports success`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment(savedKeys = emptySet())

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onApiKeyInputChange("sk-secret-key")
            environment.viewModel.probe()
            val content = awaitContent { it.probe is ProbeState.Success }
            assertEquals("deepseek-vl2", (content.probe as ProbeState.Success).info.model)
            assertEquals("", content.editor!!.apiKeyInput)
            assertEquals(
                listOf(
                    "saveProfile:${DEEPSEEK_PROFILE.id}",
                    "saveKey:${DEEPSEEK_PROFILE.id}",
                    "probe",
                ),
                environment.log,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `probe failure exposes error without leaking key`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()
        environment.ocrService.probeResult = CloudResult.Failure(
            CloudError(CloudErrorKind.AUTH, "invalid api key", httpStatus = 401),
        )

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onApiKeyInputChange("sk-secret-value")
            environment.viewModel.probe()
            val content = awaitContent { it.probe is ProbeState.Failed }
            val failure = content.probe as ProbeState.Failed
            assertEquals("invalid api key", failure.error.message)
            assertFalse(failure.error.message.contains("sk-secret-value"))
            assertFalse(content.editor!!.apiKeyInput.contains("sk-secret-value"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `custom effort is persisted on save`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onProtocolChange(CloudProtocol.OPENAI_CHAT)
            environment.viewModel.selectCustomEffort()
            environment.viewModel.onCustomEffortChange("xhigh")
            environment.viewModel.saveProfile()
            awaitContent { !it.savingProfile }
            val saved = environment.configRepository.profilesFlow.value.first { it.id == DEEPSEEK_PROFILE.id }
            assertEquals("xhigh", saved.effort)
            cancelAndIgnoreRemainingEvents()
        }
    }


    private suspend fun ReceiveTurbine<CloudSettingsUiState>.awaitContent(
        predicate: (CloudSettingsUiState.Content) -> Boolean = { true },
    ): CloudSettingsUiState.Content {
        while (true) {
            val item = awaitItem()
            if (item is CloudSettingsUiState.Content && predicate(item)) return item
        }
    }
}
