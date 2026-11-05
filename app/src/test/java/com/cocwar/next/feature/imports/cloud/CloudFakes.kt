package com.cocwar.next.feature.imports.cloud

import android.net.Uri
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
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

internal const val CLOUD_TEST_NOW: Long = 1_800_000_000_000L

/** 一份合法的测试供应商配置（不上网，只用于构造）。 */
internal fun testCloudProfile(
    id: String = "profile-1",
    name: String = "DeepSeek",
    model: String = "deepseek-flash",
    imageMaxSide: Int = 800,
    imageQuality: Int = 70,
): CloudProviderProfile = CloudProviderProfile(
    id = id,
    name = name,
    protocol = CloudProtocol.OPENAI_CHAT,
    baseUrl = "https://api.example.com",
    model = model,
    imageMaxSide = imageMaxSide,
    imageQuality = imageQuality,
)

/** 假配置仓库：只覆盖导入页用到的读接口；写接口一律拒绝，避免测试偷偷改配置。 */
internal class FakeCloudConfigRepository(
    var profiles: List<CloudProviderProfile> = listOf(testCloudProfile()),
    var activeProfileId: String? = "profile-1",
    var promptSettings: CloudPromptSettings = CloudPromptSettings(),
    var savedApiKeyIds: MutableSet<String> = mutableSetOf("profile-1"),
) : CloudConfigRepository {

    var hasApiKeyCalls: Int = 0
        private set

    override fun observeProfiles(): Flow<List<CloudProviderProfile>> = flowOf(profiles)

    override fun observeActiveProfileId(): Flow<String?> = flowOf(activeProfileId)

    override fun observePromptSettings(): Flow<CloudPromptSettings> = flowOf(promptSettings)

    override suspend fun getProfile(profileId: String): CloudProviderProfile? =
        profiles.firstOrNull { it.id == profileId }

    override suspend fun hasApiKey(profileId: String): Boolean {
        hasApiKeyCalls++
        return profileId in savedApiKeyIds
    }

    override suspend fun saveProfile(profile: CloudProviderProfile) {
        profiles = profiles.filterNot { it.id == profile.id } + profile
    }

    override suspend fun deleteProfile(profileId: String) {
        profiles = profiles.filterNot { it.id == profileId }
        savedApiKeyIds = savedApiKeyIds.filterNot { it == profileId }.toMutableSet()
    }

    override suspend fun setActiveProfile(profileId: String?) {
        activeProfileId = profileId
    }

    override suspend fun saveApiKey(profileId: String, apiKey: String) {
        savedApiKeyIds += profileId
    }

    override suspend fun clearApiKey(profileId: String) {
        savedApiKeyIds -= profileId
    }

    override suspend fun savePromptSettings(settings: CloudPromptSettings) {
        promptSettings = settings
    }
}

/** 假识别器：记录调用与参数，可用 [gate] 挂起以验证重复点击防抖。 */
internal class FakeCloudWarRecognizer(
    var outcome: CloudImportOutcome = CloudImportOutcome.Success(CLOUD_TEST_CSV),
) : CloudWarRecognizer {

    var calls: Int = 0
        private set
    var lastUris: List<Uri> = emptyList()
        private set
    var lastType: WarType? = null
        private set
    var lastProfile: CloudProviderProfile? = null
        private set
    var lastSettings: CloudPromptSettings? = null
        private set
    val phases: MutableList<CloudImportPhase> = mutableListOf()

    var gate: CompletableDeferred<Unit>? = null

    override suspend fun recognize(
        uris: List<Uri>,
        type: WarType,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome {
        calls++
        lastUris = uris
        lastType = type
        lastProfile = profile
        lastSettings = promptSettings
        onPhase(CloudImportPhase.DECODING)
        phases += CloudImportPhase.DECODING
        gate?.await()
        onPhase(CloudImportPhase.UPLOADING)
        phases += CloudImportPhase.UPLOADING
        return outcome
    }
}

/** 假云识别服务（importer 测试用）：默认返回一份可解析的战报 JSON。 */
internal class FakeCloudOcrService(
    var response: CloudResult<CloudOcrResponse> = CloudResult.Success(
        CloudOcrResponse(text = VALID_WAR_JSON, elapsedMs = 42),
    ),
) : CloudOcrService {

    var recognizeCalls: Int = 0
        private set
    var lastProfile: CloudProviderProfile? = null
        private set
    var lastPrompt: String? = null
        private set
    var lastImages: List<CloudImage> = emptyList()
        private set

    override suspend fun fetchModels(profile: CloudProviderProfile): CloudResult<List<CloudModelInfo>> =
        CloudResult.Failure(CloudError(CloudErrorKind.UNSUPPORTED_PROTOCOL, "测试未使用模型发现"))

    override suspend fun probe(profile: CloudProviderProfile): CloudResult<CloudProbeInfo> =
        CloudResult.Failure(CloudError(CloudErrorKind.UNSUPPORTED_PROTOCOL, "测试未使用探测"))

    override suspend fun recognize(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse> {
        recognizeCalls++
        lastProfile = profile
        lastPrompt = prompt
        lastImages = images
        return response
    }
}

/** 可注入的假图片源：Uri → 内存 Bitmap。 */
internal class FakeCloudImageSource(
    private val bitmaps: Map<String, android.graphics.Bitmap>,
) : CloudImageSource {
    override fun load(uri: Uri): android.graphics.Bitmap? = bitmaps[uri.toString()]
}

/** 记录压缩参数的假压缩器（真实 JPEG 尺寸规则另有 [scaledSize] 纯函数测试）。 */
internal class RecordingCloudImageCompressor(
    private val bytes: ByteArray = byteArrayOf(1, 2, 3, 4),
) : CloudImageCompressor {

    val recordedSides: MutableList<Int> = mutableListOf()
    val recordedQualities: MutableList<Int> = mutableListOf()
    val recordedWidths: MutableList<Int> = mutableListOf()
    val recordedHeights: MutableList<Int> = mutableListOf()

    override fun compress(bitmap: android.graphics.Bitmap, maxSide: Int, quality: Int): ByteArray {
        recordedSides += maxSide
        recordedQualities += quality
        recordedWidths += bitmap.width
        recordedHeights += bitmap.height
        return bytes
    }
}

/** 一份最小合法战报 JSON（两行、含未使用占位）。 */
internal const val VALID_WAR_JSON: String = """{"rows":[
  {"rank":1,"name":"余味","totalStars":5,
   "attacks":[{"destruction":100,"opponentRank":1,"rawStars":3},
              {"destruction":80,"opponentRank":2,"rawStars":2}]},
  {"rank":2,"name":"阿强","totalStars":3,
   "attacks":[{"destruction":90,"opponentRank":2,"rawStars":2},
              {"destruction":0,"opponentRank":null,"rawStars":null}]}
]}"""

/** 与 [VALID_WAR_JSON] 对应的 CSV（假识别器直接返回，避免 VM 测试依赖解析器）。 */
internal const val CLOUD_TEST_CSV: String = """成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
余味,1,5,100,80,1,2
阿强,2,3,90,0,2""""
