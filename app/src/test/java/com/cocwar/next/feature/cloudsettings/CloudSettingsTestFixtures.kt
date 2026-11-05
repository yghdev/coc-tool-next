package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudModelInfo
import com.cocwar.next.domain.cloud.CloudOcrResponse
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudProbeInfo
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

internal val DEEPSEEK_PROFILE = CloudProviderProfile(
    id = "profile-deepseek",
    name = "DeepSeek",
    protocol = CloudProtocol.OPENAI_CHAT,
    baseUrl = "https://api.deepseek.com/v1",
    model = "deepseek-vl2",
    effort = "medium",
    maxTokens = 2048,
    temperature = 0.0,
    imageMaxSide = 1400,
    imageQuality = 84,
)

internal val OPENAI_PROFILE = CloudProviderProfile(
    id = "profile-openai",
    name = "OpenAI",
    protocol = CloudProtocol.OPENAI_RESPONSES,
    baseUrl = "https://api.openai.com/v1",
    model = "gpt-5",
    effort = null,
    maxTokens = null,
    temperature = 0.0,
    imageMaxSide = 1400,
    imageQuality = 84,
)

internal fun discoveredModels(): List<CloudModelInfo> = listOf(
    CloudModelInfo(
        id = "deepseek-vl2",
        displayName = "DeepSeek VL2",
        effortLevels = listOf("low", "medium", "high"),
        defaultEffort = "medium",
    ),
    CloudModelInfo(
        id = "deepseek-chat",
        displayName = "DeepSeek Chat",
        effortLevels = emptyList(),
    ),
)

/** profile 编辑草稿：默认填好合法值，测试按需覆盖。 */
internal fun draftOf(
    id: String = "profile-deepseek",
    name: String = "DeepSeek",
    protocol: CloudProtocol = CloudProtocol.OPENAI_CHAT,
    baseUrl: String = "https://api.deepseek.com/v1",
    model: String = "deepseek-vl2",
    effort: String? = "medium",
    useCustomEffort: Boolean = false,
    customEffort: String = "",
    maxTokens: String = "2048",
    temperature: String = "0.0",
    imageMaxSide: String = "1400",
    imageQuality: String = "84",
): ProfileDraft = ProfileDraft(
    id = id,
    name = name,
    protocol = protocol,
    baseUrl = baseUrl,
    model = model,
    effort = effort,
    useCustomEffort = useCustomEffort,
    customEffort = customEffort,
    maxTokens = maxTokens,
    temperature = temperature,
    imageMaxSide = imageMaxSide,
    imageQuality = imageQuality,
)

internal fun profileEditor(
    draft: ProfileDraft = draftOf(),
    isNew: Boolean = false,
    hasApiKey: Boolean = true,
    apiKeyInput: String = "",
    effortOptions: EffortOptions = EffortOptions.Available(COMMON_EFFORT_LEVELS, declaredByModel = false),
    error: CloudSettingsError? = null,
): ProfileEditor = ProfileEditor(
    id = draft.id,
    isNew = isNew,
    draft = draft,
    hasApiKey = hasApiKey,
    apiKeyInput = apiKeyInput,
    effortOptions = effortOptions,
    validation = validateProfileDraft(draft),
    error = error,
)

/** Compose 渲染测试用的静态状态。 */
internal fun cloudSettingsContent(
    profiles: List<CloudProviderProfile> = listOf(DEEPSEEK_PROFILE, OPENAI_PROFILE),
    activeProfileId: String? = DEEPSEEK_PROFILE.id,
    keyStatus: Map<String, Boolean> = mapOf(DEEPSEEK_PROFILE.id to true),
    editor: ProfileEditor? = null,
    prompts: CloudPromptSettings = CloudPromptSettings(),
    deleteConfirm: CloudProviderProfile? = null,
    savingProfile: Boolean = false,
    savingPrompt: Boolean = false,
    modelDiscovery: ModelDiscoveryState = ModelDiscoveryState.Idle,
    probe: ProbeState = ProbeState.Idle,
): CloudSettingsUiState.Content = CloudSettingsUiState.Content(
    profiles = profiles.sortedBy { it.name.lowercase() },
    activeProfileId = activeProfileId,
    keyStatus = keyStatus,
    editor = editor,
    promptEditor = PromptEditor.from(prompts),
    deleteConfirm = deleteConfirm,
    savingProfile = savingProfile,
    savingPrompt = savingPrompt,
    modelDiscovery = modelDiscovery,
    probe = probe,
)

/**
 * 测试环境：真实 ViewModel + fake repository/service。
 *
 * 共享 [log] 记录「保存 profile / 保存 Key / 调 service」的先后顺序，
 * 用于验证「先保存再调用」的契约。
 */
internal class CloudSettingsEnvironment(
    profiles: List<CloudProviderProfile> = listOf(DEEPSEEK_PROFILE, OPENAI_PROFILE),
    activeProfileId: String? = DEEPSEEK_PROFILE.id,
    prompts: CloudPromptSettings = CloudPromptSettings(),
    savedKeys: Set<String> = setOf(DEEPSEEK_PROFILE.id),
) {
    val log = mutableListOf<String>()
    val configRepository = FakeCloudConfigRepository(
        log = log,
        initialProfiles = profiles,
        initialActiveId = activeProfileId,
        initialPrompts = prompts,
        initialSavedKeys = savedKeys,
    )
    val ocrService = FakeCloudOcrService(log)
    val viewModel = CloudOcrSettingsViewModel(
        configRepository = configRepository,
        cloudOcrService = ocrService,
    )
}

internal class FakeCloudConfigRepository(
    private val log: MutableList<String>,
    initialProfiles: List<CloudProviderProfile>,
    initialActiveId: String?,
    initialPrompts: CloudPromptSettings,
    initialSavedKeys: Set<String>,
) : CloudConfigRepository {

    val profilesFlow = MutableStateFlow(initialProfiles)
    val activeFlow = MutableStateFlow(initialActiveId)
    val promptsFlow = MutableStateFlow(initialPrompts)
    val savedKeys: MutableSet<String> = initialSavedKeys.toMutableSet()

    var hasApiKeyError: Exception? = null
    var saveProfileError: Exception? = null

    override fun observeProfiles(): Flow<List<CloudProviderProfile>> = profilesFlow

    override fun observeActiveProfileId(): Flow<String?> = activeFlow

    override fun observePromptSettings(): Flow<CloudPromptSettings> = promptsFlow

    override suspend fun getProfile(profileId: String): CloudProviderProfile? =
        profilesFlow.value.firstOrNull { it.id == profileId }

    override suspend fun saveProfile(profile: CloudProviderProfile) {
        saveProfileError?.let { throw it }
        log += "saveProfile:${profile.id}"
        profilesFlow.value = profilesFlow.value.filterNot { it.id == profile.id } + profile
    }

    override suspend fun deleteProfile(profileId: String) {
        log += "deleteProfile:$profileId"
        profilesFlow.value = profilesFlow.value.filterNot { it.id == profileId }
        savedKeys -= profileId
        if (activeFlow.value == profileId) activeFlow.value = null
    }

    override suspend fun setActiveProfile(profileId: String?) {
        log += "setActive:$profileId"
        activeFlow.value = profileId
    }

    override suspend fun saveApiKey(profileId: String, apiKey: String) {
        log += "saveKey:$profileId"
        savedKeys += profileId
    }

    override suspend fun hasApiKey(profileId: String): Boolean {
        hasApiKeyError?.let { throw it }
        return profileId in savedKeys
    }

    override suspend fun clearApiKey(profileId: String) {
        log += "clearKey:$profileId"
        savedKeys -= profileId
    }

    override suspend fun savePromptSettings(settings: CloudPromptSettings) {
        log += "savePrompts"
        promptsFlow.value = settings
    }
}

internal class FakeCloudOcrService(private val log: MutableList<String>) : CloudOcrService {

    var fetchResult: CloudResult<List<CloudModelInfo>> = CloudResult.Success(discoveredModels())
    var probeResult: CloudResult<CloudProbeInfo> = CloudResult.Success(
        CloudProbeInfo(model = "deepseek-vl2", elapsedMs = 321, sampleText = "{\"rows\":[]}"),
    )
    var recognizeResult: CloudResult<CloudOcrResponse> =
        CloudResult.Failure(CloudError(CloudErrorKind.NETWORK, "unused"))

    val fetchedProfiles = mutableListOf<CloudProviderProfile>()
    val probedProfiles = mutableListOf<CloudProviderProfile>()

    override suspend fun fetchModels(
        profile: CloudProviderProfile,
    ): CloudResult<List<CloudModelInfo>> {
        log += "fetchModels"
        fetchedProfiles += profile
        return fetchResult
    }

    override suspend fun probe(profile: CloudProviderProfile): CloudResult<CloudProbeInfo> {
        log += "probe"
        probedProfiles += profile
        return probeResult
    }

    override suspend fun recognize(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse> {
        log += "recognize"
        return recognizeResult
    }
}
