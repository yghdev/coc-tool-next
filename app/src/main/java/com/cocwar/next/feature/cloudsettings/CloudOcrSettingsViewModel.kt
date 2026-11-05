package com.cocwar.next.feature.cloudsettings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 云端 OCR 设置页 ViewModel（M4）。
 *
 * 安全边界：
 * - UI 只注入 [CloudOcrService]（内部解密 Key），**不持有/不读取 API Key**；
 * - 新 Key 仅在 [ProfileEditor.apiKeyInput] 中暂存，保存后立即清空；
 * - 错误信息只使用 [CloudError.message]，不拼接 Key。
 *
 * 获取模型/测试连接前先保存 profile 与 Key（服务从存储读 Key）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CloudOcrSettingsViewModel @Inject constructor(
    private val configRepository: CloudConfigRepository,
    private val cloudOcrService: CloudOcrService,
) : ViewModel() {

    private val controls = MutableStateFlow(CloudSettingsControls())
    private val retryTrigger = MutableStateFlow(0)
    private val keyRefresh = MutableStateFlow(0)
    private val eventsChannel = Channel<CloudSettingsUiEvent>(Channel.BUFFERED)

    val events: Flow<CloudSettingsUiEvent> = eventsChannel.receiveAsFlow()

    private val promptController = CloudPromptController(
        configRepository = configRepository,
        scope = viewModelScope,
        controls = controls,
        currentContent = ::currentContent,
        sendMessage = ::sendMessage,
    )

    private val keyStatusFlow: Flow<Map<String, Boolean>> =
        combine(configRepository.observeProfiles(), keyRefresh) { profiles, _ -> profiles }
            .mapLatest { profiles -> profiles.associate { it.id to configRepository.hasApiKey(it.id) } }

    private val dataFlow: Flow<CloudSettingsUiState> = retryTrigger.flatMapLatest {
        combine(
            configRepository.observeProfiles(),
            configRepository.observeActiveProfileId(),
            configRepository.observePromptSettings(),
            keyStatusFlow,
            controls,
        ) { profiles, activeId, prompts, keyStatus, control ->
            buildCloudSettingsContent(profiles, activeId, prompts, keyStatus, control)
        }
            .map<CloudSettingsUiState.Content, CloudSettingsUiState> { it }
            .catch { error -> emit(CloudSettingsUiState.Failed(error.message)) }
    }

    val state: StateFlow<CloudSettingsUiState> = dataFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = CloudSettingsUiState.Loading,
    )

    fun retry() {
        retryTrigger.value += 1
    }

    // ---- 供应商列表 / 生命周期 ----

    fun startCreate() {
        val id = UUID.randomUUID().toString()
        val draft = defaultProfileDraft(id)
        controls.update {
            it.copy(
                editor = ProfileEditor(
                    id = id,
                    isNew = true,
                    draft = draft,
                    hasApiKey = false,
                    validation = validateProfileDraft(draft),
                    effortOptions = effortOptionsFor(draft.protocol, null),
                ),
                modelDiscovery = ModelDiscoveryState.Idle,
                probe = ProbeState.Idle,
            )
        }
    }

    fun startEdit(profile: CloudProviderProfile) {
        val content = currentContent() ?: return
        val draft = profileDraftOf(profile)
        val models = (content.modelDiscovery as? ModelDiscoveryState.Success)?.models.orEmpty()
        controls.update {
            it.copy(
                editor = ProfileEditor(
                    id = profile.id,
                    isNew = false,
                    draft = draft,
                    hasApiKey = content.keyStatus[profile.id] == true,
                    validation = validateProfileDraft(draft),
                    effortOptions = effortOptionsFor(
                        protocol = draft.protocol,
                        modelInfo = selectedModelInfo(models, draft.model),
                    ),
                ),
                modelDiscovery = ModelDiscoveryState.Idle,
                probe = ProbeState.Idle,
            )
        }
    }

    fun dismissEditor() {
        controls.update {
            it.copy(editor = null, modelDiscovery = ModelDiscoveryState.Idle, probe = ProbeState.Idle)
        }
    }

    fun requestDelete(profile: CloudProviderProfile) {
        controls.update { it.copy(deleteConfirm = profile) }
    }

    fun dismissDeleteDialog() {
        controls.update { it.copy(deleteConfirm = null) }
    }

    fun confirmDelete() {
        val target = controls.value.deleteConfirm ?: return
        viewModelScope.launch {
            try {
                configRepository.deleteProfile(target.id)
                controls.update { current ->
                    current.copy(
                        deleteConfirm = null,
                        editor = current.editor?.takeUnless { it.id == target.id },
                    )
                }
                keyRefresh.value += 1
                sendMessage(CloudSettingsMessage.ProfileDeleted(target.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(CloudSettingsMessage.OperationFailed(e.message))
            }
        }
    }

    fun setActiveProfile(profileId: String) {
        viewModelScope.launch {
            try {
                configRepository.setActiveProfile(profileId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(CloudSettingsMessage.OperationFailed(e.message))
            }
        }
    }

    // ---- 编辑表单字段 ----
    fun onNameChange(value: String) = updateDraft { it.copy(name = value) }
    fun onProtocolChange(protocol: CloudProtocol) = updateDraft { it.copy(protocol = protocol) }
    fun onBaseUrlChange(value: String) = updateDraft { it.copy(baseUrl = value) }
    fun onModelChange(value: String) = updateDraft { it.copy(model = value) }
    fun onMaxTokensChange(value: String) = updateDraft { it.copy(maxTokens = value) }
    fun onTemperatureChange(value: String) = updateDraft { it.copy(temperature = value) }
    fun onImageMaxSideChange(value: String) = updateDraft { it.copy(imageMaxSide = value) }
    fun onImageQualityChange(value: String) = updateDraft { it.copy(imageQuality = value) }
    fun onApiKeyInputChange(value: String) {
        updateEditor { it.copy(apiKeyInput = value) }
    }
    fun selectEffort(level: String?) {
        updateDraft { it.copy(effort = level, useCustomEffort = false, customEffort = "") }
    }
    fun selectCustomEffort() {
        updateDraft { it.copy(useCustomEffort = true) }
    }
    fun onCustomEffortChange(value: String) {
        updateDraft { it.copy(useCustomEffort = true, customEffort = value) }
    }

    // ---- 保存 / 探测 ----

    fun saveProfile() {
        val editor = currentEditor() ?: return
        val firstError = firstDraftError(editor.draft)
        if (firstError != null) {
            controls.update { it.copy(editor = editor.copy(error = firstError)) }
            sendMessage(CloudSettingsMessage.FormInvalid)
            return
        }
        if (controls.value.savingProfile) return
        val profile = buildProfile(editor.draft) ?: return
        controls.update { it.copy(savingProfile = true) }
        viewModelScope.launch {
            try {
                persistProfileAndKey(profile, editor)
                sendMessage(CloudSettingsMessage.ProfileSaved(profile.name))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(CloudSettingsMessage.OperationFailed(e.message))
            } finally {
                controls.update { it.copy(savingProfile = false) }
            }
        }
    }

    /** 获取模型：先保存 profile 与 Key，再调 service（service 内部读 Key）。 */
    fun fetchModels() {
        val editor = currentEditor() ?: return
        val clientProfile = buildClientProfile(editor.draft)
        if (clientProfile == null) {
            controls.update { it.copy(editor = it.editor?.copy(error = CloudSettingsError.BaseUrlInvalid)) }
            sendMessage(CloudSettingsMessage.FormInvalid)
            return
        }
        if (requiresKeyInput(editor)) return
        controls.update {
            it.copy(
                modelDiscovery = ModelDiscoveryState.Loading,
                editor = it.editor?.copy(error = null),
            )
        }
        viewModelScope.launch {
            try {
                persistProfileAndKey(clientProfile, editor)
                when (val result = cloudOcrService.fetchModels(clientProfile)) {
                    is CloudResult.Success -> applyModels(result.value)
                    is CloudResult.Failure -> controls.update {
                        it.copy(modelDiscovery = ModelDiscoveryState.Failed(result.error))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                controls.update { it.copy(modelDiscovery = ModelDiscoveryState.Failed(networkError(e))) }
            }
        }
    }

    /** 测试连接：校验完整表单 → 保存 profile 与 Key → probe。 */
    fun probe() {
        val editor = currentEditor() ?: return
        val firstError = firstDraftError(editor.draft)
        if (firstError != null) {
            controls.update { it.copy(editor = editor.copy(error = firstError)) }
            sendMessage(CloudSettingsMessage.FormInvalid)
            return
        }
        val profile = buildProfile(editor.draft) ?: return
        if (requiresKeyInput(editor)) return
        controls.update {
            it.copy(
                probe = ProbeState.Loading,
                editor = it.editor?.copy(error = null),
            )
        }
        viewModelScope.launch {
            try {
                persistProfileAndKey(profile, editor)
                when (val result = cloudOcrService.probe(profile)) {
                    is CloudResult.Success -> controls.update {
                        it.copy(probe = ProbeState.Success(result.value))
                    }
                    is CloudResult.Failure -> controls.update {
                        it.copy(probe = ProbeState.Failed(result.error))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                controls.update { it.copy(probe = ProbeState.Failed(networkError(e))) }
            }
        }
    }

    // ---- 提示词（委托给 CloudPromptController） ----
    fun onWarPromptChange(value: String) = promptController.onWarPromptChange(value)
    fun onRosterPromptChange(value: String) = promptController.onRosterPromptChange(value)
    fun onIncludeRosterChange(enabled: Boolean) = promptController.onIncludeRosterChange(enabled)
    fun onAppendOutputContractChange(enabled: Boolean) =
        promptController.onAppendOutputContractChange(enabled)
    fun onAutoCropChange(enabled: Boolean) = promptController.onAutoCropChange(enabled)

    fun restoreDefaultPrompts() = promptController.restoreDefaultPrompts()

    fun savePrompts() = promptController.savePrompts()

    // ---- 内部 ----

    /** 先保存 profile，再保存（可能存在的）新 Key 并清空明文状态。 */
    private suspend fun persistProfileAndKey(
        profile: CloudProviderProfile,
        editor: ProfileEditor,
    ) {
        configRepository.saveProfile(profile)
        val key = editor.apiKeyInput.trim()
        if (key.isNotEmpty()) {
            configRepository.saveApiKey(profile.id, key)
            controls.update { current ->
                current.copy(editor = current.editor?.copy(hasApiKey = true, apiKeyInput = ""))
            }
            keyRefresh.value += 1
        }
    }

    /** 已保存 Key 不提供读回：没有新输入时无法获取模型/探测。 */
    private fun requiresKeyInput(editor: ProfileEditor): Boolean {
        if (editor.apiKeyInput.isNotBlank() || editor.hasApiKey) return false
        controls.update {
            it.copy(editor = it.editor?.copy(error = CloudSettingsError.ApiKeyRequired))
        }
        sendMessage(CloudSettingsMessage.ApiKeyRequired)
        return true
    }

    private fun applyModels(models: List<CloudModelInfo>) {
        controls.update { current ->
            val editor = current.editor
            current.copy(
                modelDiscovery = ModelDiscoveryState.Success(models),
                editor = editor?.copy(
                    effortOptions = effortOptionsFor(
                        protocol = editor.draft.protocol,
                        modelInfo = selectedModelInfo(models, editor.draft.model),
                    ),
                ),
            )
        }
    }

    private fun updateDraft(transform: (ProfileDraft) -> ProfileDraft) {
        controls.update { current ->
            val editor = current.editor ?: return@update current
            val models = (controls.value.modelDiscovery as? ModelDiscoveryState.Success)?.models.orEmpty()
            current.copy(editor = editor.withDraft(transform(editor.draft), models))
        }
    }

    private fun updateEditor(transform: (ProfileEditor) -> ProfileEditor) {
        controls.update { current ->
            val editor = current.editor ?: return@update current
            current.copy(editor = transform(editor))
        }
    }

    private fun currentContent(): CloudSettingsUiState.Content? =
        state.value as? CloudSettingsUiState.Content

    private fun currentEditor(): ProfileEditor? = controls.value.editor

    private fun sendMessage(message: CloudSettingsMessage) {
        eventsChannel.trySend(CloudSettingsUiEvent.Message(message))
    }

    private fun networkError(error: Exception): CloudError = CloudError(
        kind = CloudErrorKind.NETWORK,
        message = error.message?.takeIf { it.isNotBlank() } ?: error::class.java.simpleName,
    )

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
