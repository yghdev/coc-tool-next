package com.cocwar.next.data.cloud

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

/**
 * 云通道的轻量 JSON 读取工具（M4）。
 *
 * 领域模型是冻结的纯 Kotlin data class（没有 `@Serializable`），
 * 因此 data 层用 `kotlinx.serialization.json` 的 DOM API 手工映射；
 * 所有读取都是**容错**的：字段缺失/类型不对返回 null，由上层决定 fallback 或报错。
 */
internal object CloudJson {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    fun parseObjectOrNull(text: String): JsonObject? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return try {
            json.parseToJsonElement(trimmed) as? JsonObject
        } catch (exception: SerializationException) {
            null
        } catch (exception: IllegalArgumentException) {
            null
        }
    }

    /**
     * 从错误响应体里提取服务商的可读 message（截断到 [MAX_ERROR_MESSAGE]）。
     *
     * 只读 `error.message` / `message` / `error` 这三个常见字段；绝不拼接请求头或 Key。
     */
    fun providerMessage(body: String): String? {
        val root = parseObjectOrNull(body) ?: return null
        val message = root.obj("error")?.string("message")
            ?: root.string("message")
            ?: root.string("error")
            ?: root.obj("error")?.string("type")
        return message?.trim()?.take(MAX_ERROR_MESSAGE)?.takeIf { it.isNotEmpty() }
    }

    private const val MAX_ERROR_MESSAGE: Int = 300
}

// ---------------------------------------------------------------------------
// 容错字段读取（顶层扩展，同包内直接可用）
// ---------------------------------------------------------------------------

internal fun JsonObject.string(name: String): String? =
    (this[name] as? JsonPrimitive)?.contentOrNull

internal fun JsonObject.int(name: String): Int? =
    (this[name] as? JsonPrimitive)?.intOrNull

internal fun JsonObject.long(name: String): Long? =
    (this[name] as? JsonPrimitive)?.longOrNull

internal fun JsonObject.boolean(name: String): Boolean? =
    (this[name] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.obj(name: String): JsonObject? = this[name] as? JsonObject

internal fun JsonObject.array(name: String): JsonArray? = this[name] as? JsonArray

internal fun JsonElement.stringOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
