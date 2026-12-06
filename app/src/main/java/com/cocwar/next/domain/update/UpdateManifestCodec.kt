package com.cocwar.next.domain.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 清单解码结果：解析失败是**值**而不是异常——网络/格式问题不该冒泡成崩溃。 */
sealed interface UpdateManifestResult {
    data class Valid(val manifest: UpdateManifest) : UpdateManifestResult

    /** @param reason 机器可读的失败原因（界面文案由 UI 层映射，不在领域层拼中文） */
    data class Invalid(val reason: String) : UpdateManifestResult
}

/**
 * 更新清单（`update.json` / `update-beta.json`）的解码器（PRD FR-13.5）。
 *
 * 三条硬规则：
 * 1. **必填字段缺一不可**：宁可检查失败，也不要拿一个校验不了的清单去下载安装包；
 * 2. `apkUrl` 必须是 https——明文 http 会被系统拦，而且给中间人留了换包的口子；
 * 3. 不认识的字段一律忽略：老客户端遇到新字段要能照常工作（前向兼容）。
 */
object UpdateManifestCodec {

    /** SHA-256 只接受小写十六进制：大小写混写在比较时容易出错，干脆在入口统一。 */
    private val SHA256_PATTERN = Regex("^[0-9a-f]{64}$")

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    fun decode(raw: String): UpdateManifestResult {
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return UpdateManifestResult.Invalid("not-json")

        val versionCode = root.int("versionCode")?.takeIf { it > 0 }
            ?: return UpdateManifestResult.Invalid("versionCode")
        val versionName = root.string("versionName")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return UpdateManifestResult.Invalid("versionName")
        val apkUrl = root.string("apkUrl")?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: return UpdateManifestResult.Invalid("apkUrl")
        val sizeBytes = root.long("sizeBytes")?.takeIf { it > 0 }
            ?: return UpdateManifestResult.Invalid("sizeBytes")
        val sha256 = root.string("sha256")?.trim()?.lowercase()?.takeIf { SHA256_PATTERN.matches(it) }
            ?: return UpdateManifestResult.Invalid("sha256")

        return UpdateManifestResult.Valid(
            UpdateManifest(
                versionCode = versionCode,
                versionName = versionName,
                publishedAt = root.long("publishedAt"),
                notes = root.string("notes")?.trim()?.takeIf { it.isNotEmpty() },
                notesUrl = root.string("notesUrl")?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) },
                apkUrl = apkUrl,
                sizeBytes = sizeBytes,
                sha256 = sha256,
                minSupportedVersionCode = root.int("minSupportedVersionCode"),
            ),
        )
    }

    private fun JsonObject.int(name: String): Int? =
        runCatching { this[name]?.jsonPrimitive?.contentOrNull?.toInt() }.getOrNull()

    private fun JsonObject.long(name: String): Long? =
        runCatching { this[name]?.jsonPrimitive?.contentOrNull?.toLong() }.getOrNull()

    private fun JsonObject.string(name: String): String? =
        runCatching { this[name]?.jsonPrimitive?.contentOrNull }.getOrNull()
}
