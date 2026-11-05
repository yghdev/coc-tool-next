package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 云配置的 DataStore JSON 编解码（M4）。
 *
 * 为什么手工编解码：领域模型是冻结的纯 data class（无 `@Serializable`），
 * 且**解码必须容错**——配置损坏/升级残留不能导致设置页崩溃，坏数据回退到默认值。
 * 这些偏好属于 UI 配置，**不进备份**（PRD 7.8）。
 */
internal object CloudConfigCodec {

    fun encodeProfiles(profiles: List<CloudProviderProfile>): String =
        buildJsonObject {
            put("profiles", JsonArray(profiles.map { profile -> encodeProfile(profile) }))
        }.toString()

    fun decodeProfiles(raw: String?): List<CloudProviderProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = CloudJson.parseObjectOrNull(raw) ?: return emptyList()
        val array = root.array("profiles") ?: return emptyList()
        return array.mapNotNull { element -> decodeProfile(element as? JsonObject) }
    }

    private fun encodeProfile(profile: CloudProviderProfile): JsonObject = buildJsonObject {
        put("id", profile.id)
        put("name", profile.name)
        put("protocol", profile.protocol.name)
        put("baseUrl", profile.baseUrl)
        put("model", profile.model)
        profile.effort?.let { put("effort", it) }
        profile.maxTokens?.let { put("maxTokens", it) }
        put("temperature", profile.temperature)
        put("imageMaxSide", profile.imageMaxSide)
        put("imageQuality", profile.imageQuality)
    }

    private fun decodeProfile(obj: JsonObject?): CloudProviderProfile? {
        if (obj == null) return null
        val id = obj.string("id") ?: return null
        val name = obj.string("name") ?: return null
        val protocol = obj.string("protocol")?.let { wire ->
            runCatching { CloudProtocol.valueOf(wire) }.getOrNull()
        } ?: return null
        val baseUrl = obj.string("baseUrl") ?: return null
        val model = obj.string("model") ?: return null
        val temperature = (obj["temperature"] as? kotlinx.serialization.json.JsonPrimitive)
            ?.let { runCatching { it.content.toDouble() }.getOrNull() } ?: 0.0
        val imageMaxSide = obj.int("imageMaxSide") ?: 1400
        val imageQuality = obj.int("imageQuality") ?: 84
        val maxTokens = obj.int("maxTokens")
        return runCatching {
            CloudProviderProfile(
                id = id,
                name = name,
                protocol = protocol,
                baseUrl = baseUrl,
                model = model,
                effort = obj.string("effort"),
                maxTokens = maxTokens,
                temperature = temperature,
                imageMaxSide = imageMaxSide,
                imageQuality = imageQuality,
            )
        }.getOrNull()
    }

    fun encodePromptSettings(settings: CloudPromptSettings): String = buildJsonObject {
        put("warPrompt", settings.warPrompt)
        put("rosterPrompt", settings.rosterPrompt)
        put("includeRoster", settings.includeRoster)
        put("appendOutputContract", settings.appendOutputContract)
        put("autoCrop", settings.autoCrop)
    }.toString()

    fun decodePromptSettings(raw: String?): CloudPromptSettings {
        if (raw.isNullOrBlank()) return CloudPromptSettings()
        val root = CloudJson.parseObjectOrNull(raw) ?: return CloudPromptSettings()
        val warPrompt = root.string("warPrompt")?.takeIf { it.isNotBlank() }
            ?: return CloudPromptSettings()
        val rosterPrompt = root.string("rosterPrompt")?.takeIf { it.isNotBlank() }
            ?: return CloudPromptSettings()
        return runCatching {
            CloudPromptSettings(
                warPrompt = warPrompt,
                rosterPrompt = rosterPrompt,
                includeRoster = root.boolean("includeRoster") ?: true,
                appendOutputContract = root.boolean("appendOutputContract") ?: true,
                autoCrop = root.boolean("autoCrop") ?: true,
            )
        }.getOrDefault(CloudPromptSettings())
    }
}
