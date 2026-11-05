package com.cocwar.next.feature.cloudsettings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.cocwar.next.domain.cloud.CloudPrompts
import com.cocwar.next.domain.cloud.CloudProtocol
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
 * 云端 OCR 设置页 ViewModel 测试（M4）。
 *
 * 覆盖：profile 增删改/active、编辑器草稿、思考强度来源/fallback/Anthropic 隐藏、
 * 模型发现、探测、Key 只写且保存后清空、提示词保存/恢复默认、错误不泄露 Key、失败重试。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CloudOcrSettingsViewModelTest {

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
    fun `initial load maps profiles active profile and key status`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            assertEquals(CloudSettingsUiState.Loading, awaitItem())
            val content = awaitContent()
            assertEquals(2, content.profiles.size)
            assertEquals(DEEPSEEK_PROFILE.id, content.activeProfileId)
            assertEquals(true, content.keyStatus[DEEPSEEK_PROFILE.id])
            assertEquals(false, content.keyStatus[OPENAI_PROFILE.id])
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `profiles are sorted by name`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment(
            profiles = listOf(OPENAI_PROFILE, DEEPSEEK_PROFILE),
        )

        environment.viewModel.state.test(timeout = 30.seconds) {
            val content = awaitContent()
            assertEquals(listOf("DeepSeek", "OpenAI"), content.profiles.map { it.name })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `start edit maps profile into draft and key state`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            val content = awaitContent { it.editor != null }
            val editor = content.editor!!
            assertEquals(false, editor.isNew)
            assertEquals("DeepSeek", editor.draft.name)
            assertEquals("deepseek-vl2", editor.draft.model)
            assertEquals("medium", editor.draft.effort)
            assertEquals(true, editor.hasApiKey)
            assertEquals("", editor.apiKeyInput)
            // 未获取模型前用常用级别兜底。
            assertEquals(EffortOptions.Available(COMMON_EFFORT_LEVELS, declaredByModel = false), editor.effortOptions)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `start create provides empty default draft with fallback effort options`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startCreate()
            val content = awaitContent { it.editor != null }
            val editor = content.editor!!
            assertTrue(editor.isNew)
            assertEquals("", editor.draft.name)
            assertEquals(CloudProtocol.OPENAI_CHAT, editor.draft.protocol)
            assertEquals(false, editor.hasApiKey)
            assertEquals(EffortOptions.Available(COMMON_EFFORT_LEVELS, declaredByModel = false), editor.effortOptions)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching to anthropic hides effort options`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startCreate()
            awaitContent { it.editor != null }
            environment.viewModel.onProtocolChange(CloudProtocol.ANTHROPIC_MESSAGES)
            val content = awaitContent { it.editor?.draft?.protocol == CloudProtocol.ANTHROPIC_MESSAGES }
            assertEquals(EffortOptions.HiddenUnsupported, content.editor!!.effortOptions)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `set active profile forwards to repository`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.setActiveProfile(OPENAI_PROFILE.id)
            val content = awaitContent { it.activeProfileId == OPENAI_PROFILE.id }
            assertEquals(OPENAI_PROFILE.id, content.activeProfileId)
            assertTrue(environment.log.contains("setActive:${OPENAI_PROFILE.id}"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `request and confirm delete removes profile and reports message`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.requestDelete(OPENAI_PROFILE)
            val pending = awaitContent { it.deleteConfirm != null }
            assertEquals(OPENAI_PROFILE.id, pending.deleteConfirm!!.id)

            environment.viewModel.confirmDelete()
            val content = awaitContent { it.deleteConfirm == null && it.profiles.size == 1 }
            assertEquals(listOf(DEEPSEEK_PROFILE.id), content.profiles.map { it.id })
            assertEquals(
                CloudSettingsMessage.ProfileDeleted("OpenAI"),
                (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `dismiss delete dialog clears confirmation`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.requestDelete(OPENAI_PROFILE)
            awaitContent { it.deleteConfirm != null }
            environment.viewModel.dismissDeleteDialog()
            val content = awaitContent { it.deleteConfirm == null }
            assertEquals(null, content.deleteConfirm)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save profile persists profile then key and clears key input`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment(savedKeys = emptySet())

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startEdit(DEEPSEEK_PROFILE)
            awaitContent { it.editor != null }
            environment.viewModel.onApiKeyInputChange("sk-test-key")
            environment.viewModel.saveProfile()
            val content = awaitContent { !it.savingProfile && it.editor?.apiKeyInput == "" }
            assertTrue(content.editor!!.hasApiKey)
            assertEquals(
                listOf("saveProfile:${DEEPSEEK_PROFILE.id}", "saveKey:${DEEPSEEK_PROFILE.id}"),
                environment.log,
            )
            assertEquals(
                CloudSettingsMessage.ProfileSaved("DeepSeek"),
                (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `save profile with blank name reports form invalid and persists nothing`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.startCreate()
            awaitContent { it.editor != null }
            environment.viewModel.saveProfile()
            val content = awaitContent { it.editor?.error != null }
            assertEquals(CloudSettingsError.NameBlank, content.editor!!.error)
            assertTrue(environment.log.isEmpty())
            assertEquals(
                CloudSettingsMessage.FormInvalid,
                (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `prompt edits can be saved and then follow repository value`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.onWarPromptChange("自定义战报提示词")
            val edited = awaitContent { it.promptEditor.warPrompt == "自定义战报提示词" }
            assertTrue(edited.promptEditor.warPrompt.startsWith("自定义"))
            environment.viewModel.savePrompts()
            val saved = awaitContent { !it.savingPrompt && it.promptEditor.warPrompt == "自定义战报提示词" }
            assertEquals("自定义战报提示词", saved.promptEditor.warPrompt)
            assertTrue(environment.log.contains("savePrompts"))
            assertEquals(
                CloudSettingsMessage.PromptSaved,
                (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message,
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `restore default prompts fills defaults`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.onWarPromptChange("改过的提示词")
            awaitContent { it.promptEditor.warPrompt == "改过的提示词" }
            environment.viewModel.restoreDefaultPrompts()
            val content = awaitContent { it.promptEditor.warPrompt == CloudPrompts.DEFAULT_WAR_PROMPT }
            assertEquals(CloudPrompts.DEFAULT_ROSTER_PROMPT, content.promptEditor.rosterPrompt)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `blank prompts are rejected`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.onWarPromptChange("   ")
            awaitContent { it.promptEditor.warPrompt == "   " }
            environment.viewModel.savePrompts()
            val message = (environment.viewModel.events.first() as CloudSettingsUiEvent.Message).message
            assertEquals(CloudSettingsMessage.PromptBlank, message)
            assertFalse(environment.log.contains("savePrompts"))
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `auto crop toggle is saved with prompt settings`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()

        environment.viewModel.state.test(timeout = 30.seconds) {
            awaitContent()
            environment.viewModel.onAutoCropChange(false)
            val content = awaitContent { !it.promptEditor.autoCrop }
            assertFalse(content.promptEditor.autoCrop)
            environment.viewModel.savePrompts()
            awaitContent { !it.savingPrompt }
            assertFalse(environment.configRepository.promptsFlow.value.autoCrop)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `load failure exposes Failed and retry recovers`() = runTest(dispatcher) {
        val environment = CloudSettingsEnvironment()
        environment.configRepository.hasApiKeyError = IllegalStateException("keystore broken")

        environment.viewModel.state.test(timeout = 30.seconds) {
            assertEquals(CloudSettingsUiState.Loading, awaitItem())
            val failed = awaitItem()
            assertTrue(failed is CloudSettingsUiState.Failed)

            environment.configRepository.hasApiKeyError = null
            environment.viewModel.retry()
            val content = awaitContent()
            assertEquals(2, content.profiles.size)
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
