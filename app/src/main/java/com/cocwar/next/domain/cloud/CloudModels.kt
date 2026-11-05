package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.flow.Flow

/**
 * 云端 OCR 领域契约（M4，可选云通道）。
 *
 * 设计边界：
 * - 协议适配、HTTP、Key 加密属于 data 层；
 * - 本文件只描述「用户配置 / 模型能力 / 请求结果 / 配置读写接口」；
 * - UI 不感知 OpenAI/Anthropic 的报文差异，只与 [CloudOcrClient] 和 [CloudConfigRepository] 交互。
 */
enum class CloudProtocol {
    /** OpenAI 兼容 `/chat/completions`（DeepSeek、Qwen、多数中转）。 */
    OPENAI_CHAT,

    /** OpenAI Responses API `/responses`。 */
    OPENAI_RESPONSES,

    /** Anthropic 原生 `/v1/messages`。 */
    ANTHROPIC_MESSAGES,
}

enum class CloudCapabilitySource {
    /** `/models` 接口真实声明。 */
    DISCOVERED,

    /** 接口没给能力时的内置兜底表。 */
    FALLBACK,

    /** 用户手动填写/覆盖。 */
    MANUAL,
}

/** 单个模型能力；[effortLevels] 为空表示该接口未声明思考强度。 */
data class CloudModelInfo(
    val id: String,
    val displayName: String? = null,
    val supportsImage: Boolean? = null,
    val effortLevels: List<String> = emptyList(),
    val defaultEffort: String? = null,
    val maxOutputTokens: Long? = null,
    val contextWindow: Long? = null,
    val source: CloudCapabilitySource = CloudCapabilitySource.DISCOVERED,
) {
    init {
        require(id.isNotBlank()) { "模型 id 不能为空" }
        require(effortLevels.distinct().size == effortLevels.size) { "思考强度不能重复" }
    }
}

/** 用户保存的一组供应商配置。API Key 不在这里，由加密存储单独保存。 */
data class CloudProviderProfile(
    val id: String,
    val name: String,
    val protocol: CloudProtocol,
    val baseUrl: String,
    val model: String,
    /** 空 = 用模型/接口默认，不发送思考强度字段。 */
    val effort: String? = null,
    /** 空 = 用接口默认；Anthropic 协议要求填。 */
    val maxTokens: Int? = null,
    val temperature: Double = 0.0,
    /** 上传前长边压缩像素。 */
    val imageMaxSide: Int = 1400,
    /** JPEG 质量 1..100。 */
    val imageQuality: Int = 84,
) {
    init {
        require(id.isNotBlank()) { "配置 id 不能为空" }
        require(name.isNotBlank()) { "配置名不能为空" }
        require(baseUrl.startsWith("https://") || baseUrl.startsWith("http://")) {
            "Base URL 必须是 http(s)://：$baseUrl"
        }
        require(model.isNotBlank()) { "模型名不能为空" }
        require(temperature in 0.0..2.0) { "temperature 必须在 0..2" }
        require(imageMaxSide in 512..4096) { "图片长边必须在 512..4096" }
        require(imageQuality in 30..100) { "JPEG 质量必须在 30..100" }
        require(maxTokens == null || maxTokens > 0) { "maxTokens 必须为正数或空" }
    }
}

/** 用户可编辑的提示词 + 处理开关。 */
data class CloudPromptSettings(
    val warPrompt: String = CloudPrompts.DEFAULT_WAR_PROMPT,
    val rosterPrompt: String = CloudPrompts.DEFAULT_ROSTER_PROMPT,
    /** 是否把在册花名册名字注入提示词（提高姓名准确率，关闭更保护隐私）。 */
    val includeRoster: Boolean = true,
    /** 是否在用户提示词后追加固定 JSON 输出契约。 */
    val appendOutputContract: Boolean = true,
    /** 上传前是否自动裁剪表格区域。 */
    val autoCrop: Boolean = true,
) {
    init {
        require(warPrompt.isNotBlank()) { "战报提示词不能为空" }
        require(rosterPrompt.isNotBlank()) { "花名册提示词不能为空" }
    }
}

/** 默认提示词与固定输出契约（UI 可见；用户可以改任务描述，但契约不应被删）。 */
object CloudPrompts {
    const val PLACEHOLDER_ROSTER = "{{roster}}"
    const val PLACEHOLDER_IMAGE_COUNT = "{{image_count}}"

    const val DEFAULT_WAR_PROMPT = """你在把《部落冲突》部落战页面截图转录成结构化数据。
共有 {{image_count}} 张连续滚动截图，来自同一场战报，内容有重叠；请合并去重，按排名升序输出每位成员。
name 优先从以下在册名单精确匹配（允许纠正近形字、尾部图标误识别）：
{{roster}}
totalStars 抄成员行右侧金色框的游戏显示值 0-6，不要用逐刀星数相加。
每次进攻取「第1次进攻」「第2次进攻」的摧毁率与对手序号；「未使用」输出 0/null/null；看不清用 -1。"""

    const val DEFAULT_ROSTER_PROMPT = """你在把《部落冲突》部落成员列表截图转录成结构化数据。
共有 {{image_count}} 张连续滚动截图，内容有重叠；请合并去重，输出全部在册成员。
name 优先与以下已知名单精确匹配（允许纠正近形字、尾部图标误识别）：
{{roster}}"""

    const val WAR_OUTPUT_CONTRACT = """只输出 JSON，不要 Markdown/解释：
{"rows":[{"rank":1,"name":"成员名","totalStars":6,
  "attacks":[{"destruction":100,"opponentRank":22,"rawStars":3},
             {"destruction":100,"opponentRank":24,"rawStars":3}]}]}"""

    const val ROSTER_OUTPUT_CONTRACT = """只输出 JSON，不要 Markdown/解释：
{"members":[{"name":"名字","role":"首领/副首领/长老/成员"}]}"""
}

/** 上传图片的二进制载体（data 层负责压缩/编码）。 */
class CloudImage(
    val bytes: ByteArray,
    val mimeType: String = "image/jpeg",
)

/** 云端原始文本回复；JSON 解析由 domain/cloud 的解析器负责。 */
data class CloudOcrResponse(
    val text: String,
    val elapsedMs: Long,
    val promptTokens: Int? = null,
    val completionTokens: Int? = null,
    val totalTokens: Int? = null,
)

data class CloudProbeInfo(
    val model: String,
    val elapsedMs: Long,
    val effort: String? = null,
    val sampleText: String? = null,
)

sealed interface CloudResult<out T> {
    data class Success<T>(val value: T) : CloudResult<T>
    data class Failure(val error: CloudError) : CloudResult<Nothing>
}

enum class CloudErrorKind {
    NO_API_KEY,
    NETWORK,
    AUTH,
    HTTP,
    INVALID_RESPONSE,
    UNSUPPORTED_PROTOCOL,
    UNSUPPORTED_IMAGE,
}

data class CloudError(
    val kind: CloudErrorKind,
    val message: String,
    val httpStatus: Int? = null,
)

/** 网络适配器：协议差异全部在实现内部，UI 只调这三个方法。 */
interface CloudOcrClient {

    /** 通过 `base_url/models`（不同协议路径不同）获取可用模型与能力声明。 */
    suspend fun fetchModels(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<List<CloudModelInfo>>

    /** 用 1x1 图片做一次最小真实请求，验证 Key/模型/图片能力/思考参数。 */
    suspend fun probe(
        profile: CloudProviderProfile,
        apiKey: String,
    ): CloudResult<CloudProbeInfo>

    /** 识别一组图片，返回模型原始文本（后续用 CloudResponseParser 解析）。 */
    suspend fun recognize(
        profile: CloudProviderProfile,
        apiKey: String,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse>
}

/** 配置/Key/提示词/裁剪开关的读写入口。 */
interface CloudConfigRepository {
    fun observeProfiles(): Flow<List<CloudProviderProfile>>
    fun observeActiveProfileId(): Flow<String?>
    fun observePromptSettings(): Flow<CloudPromptSettings>

    suspend fun getProfile(profileId: String): CloudProviderProfile?
    suspend fun saveProfile(profile: CloudProviderProfile)
    suspend fun deleteProfile(profileId: String)
    suspend fun setActiveProfile(profileId: String?)

    /** Key 只允许写入/检查/清除，不提供读回接口，避免泄露到 UI/日志。 */
    suspend fun saveApiKey(profileId: String, apiKey: String)
    suspend fun hasApiKey(profileId: String): Boolean
    suspend fun clearApiKey(profileId: String)

    suspend fun savePromptSettings(settings: CloudPromptSettings)
}
