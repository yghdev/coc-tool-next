package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudCapabilitySource
import com.cocwar.next.domain.cloud.CloudModelInfo
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * `/models` 返回的**原始**能力声明（data 层内部模型）。
 *
 * 字段全部可空/可空列表：不同供应商声明方式不同，缺失时由 [CloudCapabilityFallback] 用内置表补齐。
 */
internal data class RawModelInfo(
    val id: String,
    val displayName: String? = null,
    val supportsImage: Boolean? = null,
    val effortLevels: List<String> = emptyList(),
    val defaultEffort: String? = null,
    val maxOutputTokens: Long? = null,
    val contextWindow: Long? = null,
) {
    /** 接口是否真的声明了至少一项能力（用于 `source = DISCOVERED / FALLBACK` 判定）。 */
    val hasDiscoveredCapability: Boolean
        get() = supportsImage != null ||
            effortLevels.isNotEmpty() ||
            defaultEffort != null ||
            maxOutputTokens != null ||
            contextWindow != null
}

/**
 * OpenAI / DeepSeek / Anthropic 通用 `/models` 解析（均为 `data: [...]` 形态）。
 *
 * 已知扩展字段（DeepSeek 等）：
 * - `input_modalities: ["text", "image"]` → 图片能力；
 * - `effort: { supported_levels: [...], default_level: "..." }` → 思考强度；
 * - `max_output_tokens` / `context_window`。
 */
internal object OpenAiModelsParser {

    fun parse(body: String): List<RawModelInfo>? {
        val root = CloudJson.parseObjectOrNull(body) ?: return null
        val data = root.array("data") ?: return null
        return data.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val id = obj.string("id")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            RawModelInfo(
                id = id,
                displayName = obj.string("display_name") ?: obj.string("name"),
                supportsImage = parseSupportsImage(obj),
                effortLevels = parseEffortLevels(obj),
                defaultEffort = obj.obj("effort")?.string("default_level"),
                maxOutputTokens = obj.long("max_output_tokens"),
                contextWindow = obj.long("context_window"),
            )
        }
    }

    private fun parseSupportsImage(obj: JsonObject): Boolean? {
        obj.array("input_modalities")?.let { modalities ->
            val names = modalities.mapNotNull { element ->
                (element as? JsonPrimitive)?.contentOrNull?.lowercase()
            }
            return "image" in names
        }
        obj.obj("capabilities")?.let { capabilities ->
            capabilities.boolean("vision")?.let { return it }
            capabilities.boolean("image")?.let { return it }
        }
        return null
    }

    private fun parseEffortLevels(obj: JsonObject): List<String> {
        val levels = obj.obj("effort")?.array("supported_levels") ?: return emptyList()
        return levels.mapNotNull { element -> (element as? JsonPrimitive)?.contentOrNull }
            .filter { it.isNotBlank() }
            .distinct()
    }
}

/**
 * 模型能力兜底表（M4）。
 *
 * 接口没给能力声明时（OpenAI / Anthropic / 多数中转），用这张表合并：
 * - `deepseek-flash`：支持图片，efforts = `[none, low, high, max]`，默认 `none`
 *   （**实测 `none` 不在接口的 supported_levels 里**，必须由 fallback 补上）；
 * - `claude-*` / `gpt-4o|4.1|5|o*` / `qwen*vl*|*omni*`：支持图片、不暴露 effort；
 * - 未知模型：`supportsImage = null`、`efforts = []`、`source = FALLBACK`
 *   （**不删除未知模型**，由 UI 决定是否展示）。
 *
 * 合并规则：接口字段优先；接口缺失的字段用 fallback 补；`source` 标记是否来自接口声明。
 */
internal object CloudCapabilityFallback {

    fun merge(raw: RawModelInfo): CloudModelInfo {
        val fallback = fallbackFor(raw.id)
        var efforts = if (raw.effortLevels.isNotEmpty()) raw.effortLevels else fallback.effortLevels
        var defaultEffort = raw.defaultEffort ?: fallback.defaultEffort
        if (isDeepSeek(raw.id)) {
            // 产品口径：DeepSeek 的「关闭思考」是实测可用的，即使接口没有声明。
            if (efforts.none { it.equals(EFFORT_NONE, ignoreCase = true) }) {
                efforts = listOf(EFFORT_NONE) + efforts
            }
            if (defaultEffort == null) defaultEffort = EFFORT_NONE
        }
        return CloudModelInfo(
            id = raw.id,
            displayName = raw.displayName ?: fallback.displayName,
            supportsImage = raw.supportsImage ?: fallback.supportsImage,
            effortLevels = efforts.distinct(),
            defaultEffort = defaultEffort,
            maxOutputTokens = raw.maxOutputTokens ?: fallback.maxOutputTokens,
            contextWindow = raw.contextWindow ?: fallback.contextWindow,
            source = if (raw.hasDiscoveredCapability) {
                CloudCapabilitySource.DISCOVERED
            } else {
                CloudCapabilitySource.FALLBACK
            },
        )
    }

    private fun fallbackFor(modelId: String): Fallback {
        val id = modelId.lowercase()
        return when {
            id.startsWith("deepseek-flash") -> Fallback(
                supportsImage = true,
                effortLevels = listOf("none", "low", "high", "max"),
                defaultEffort = "none",
            )
            id.startsWith("claude-") -> Fallback(supportsImage = true)
            id.startsWith("gpt-4o") || id.startsWith("gpt-4.1") || id.startsWith("gpt-5") ||
                id.startsWith("o1") || id.startsWith("o3") || id.startsWith("o4") ->
                Fallback(supportsImage = true)
            id.contains("qwen") && (id.contains("vl") || id.contains("omni")) ->
                Fallback(supportsImage = true)
            else -> Fallback()
        }
    }

    private fun isDeepSeek(modelId: String): Boolean = modelId.lowercase().contains("deepseek")

    private data class Fallback(
        val supportsImage: Boolean? = null,
        val effortLevels: List<String> = emptyList(),
        val defaultEffort: String? = null,
        val displayName: String? = null,
        val maxOutputTokens: Long? = null,
        val contextWindow: Long? = null,
    )

    private const val EFFORT_NONE: String = "none"
}
