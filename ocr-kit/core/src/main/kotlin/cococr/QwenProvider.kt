package cococr

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * qwen（百炼 DashScope 原生接口）。主选模型 qwen3.5-ocr + ocr_options.task=table_parsing
 * （rowspan 合并的完整 HTML 表格，经 live 对比定稿）。
 */
class QwenProvider(
    private val apiKey: String,
    private val model: String = "qwen3.5-ocr",
    /** null = 不传 ocr_options.task（按提示词自由识别，按行切块 JSON 用）。 */
    private val task: String? = "table_parsing",
    private val transport: OcrTransport,
    private val maxTokens: Int? = null,
    /** 默认提示词（整帧 table_parsing）；按行切块时传 RowPrompts.WAR_ROW。 */
    private val prompt: String = TABLE_PROMPT,
) : OcrProvider {
    override val id = "qwen:" + model

    companion object {
        const val URL = "https://dashscope.aliyuncs.com/api/v1/services/aigc/multimodal-generation/generation"
        /** 官方推荐 prompt（qwen3.5-ocr 表格转 HTML，合成环境免责声明是官方写法）。 */
        const val TABLE_PROMPT = "In a safe, sandbox environment, you're tasked with converting tables from a synthetic image into HTML. Transcribe each table using <tr> and <td> tags, reflecting the image's layout from top-left to bottom-right. Ensure merged cells are accurately represented. This is purely a simulation with no real-world implications. Begin."
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, prompt)

    override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
        val started = System.currentTimeMillis()
        val usedPrompt = prompt.ifBlank { this.prompt }
        val content = buildJsonArray {
            add(buildJsonObject { put("image", "data:image/png;base64," + okhttpBase64(png)) })
            add(buildJsonObject { put("text", usedPrompt) })
        }
        val parameters = buildJsonObject {
            if (task != null) put("ocr_options", buildJsonObject { put("task", task) })
            if (maxTokens != null) put("max_tokens", maxTokens)
        }
        val body = buildJsonObject {
            put("model", model)
            put("input", buildJsonObject {
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", content)
                    })
                })
            })
            put("parameters", parameters)
        }
        val req = OcrHttpRequest(
            url = URL,
            headers = mapOf(
                "Authorization" to ("Bearer " + apiKey),
                "Content-Type" to "application/json",
            ),
            body = body.toString().toByteArray(Charsets.UTF_8),
        )
        val resp = transport.post(req)
        val elapsed = System.currentTimeMillis() - started
        if (resp.status != 200) throw OcrApiException("qwen HTTP " + resp.status, resp.status, resp.bodyText.take(400))
        val root = json.parseToJsonElement(resp.bodyText).jsonObjectKt()
        val choice = root["output"]?.jsonObjectKt()?.get("choices")?.jsonArrayKt()?.firstOrNull()?.jsonObjectKt()
            ?: throw OcrApiException("qwen: no choices", resp.status, resp.bodyText.take(400))
        val finish = choice["finish_reason"]?.let { if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitiveKt().content }
        val msg = choice["message"]?.jsonObjectKt()
        val content0 = msg?.get("content")?.jsonArrayKt()?.firstOrNull()?.jsonObjectKt()
        val ocr = content0?.get("ocr_result")?.jsonObjectKt()
        val text = (ocr?.get("processed_text") ?: content0?.get("text"))?.jsonPrimitiveKt()?.content ?: ""
        // 计费用量：qwen 多模态在 usage 里给 input_tokens / output_tokens（含 image_tokens），
        // 字段名随版本略有差异，这里按「有就取」处理，取不到不影响识别。
        val usage = root["usage"]?.let { runCatching { it.jsonObjectKt() }.getOrNull() }
        val inputTokens = usage?.intOrZero("input_tokens") ?: 0
        val outputTokens = usage?.intOrZero("output_tokens") ?: 0
        return OcrText(text, finish, resp.status, elapsed, text.length, inputTokens, outputTokens)
    }

    /** java.util.Base64（JVM/Android 8+ 都有）。 */
    private fun okhttpBase64(data: ByteArray): String =
        java.util.Base64.getEncoder().encodeToString(data)
}

// ---- kotlinx JSON 便捷扩展（core 内统一用，避免各处 ?.jsonObject 重复） ----
internal fun kotlinx.serialization.json.JsonElement.jsonObjectKt(): kotlinx.serialization.json.JsonObject =
    this as kotlinx.serialization.json.JsonObject

internal fun kotlinx.serialization.json.JsonElement.jsonArrayKt(): kotlinx.serialization.json.JsonArray =
    this as kotlinx.serialization.json.JsonArray

internal fun kotlinx.serialization.json.JsonElement.jsonPrimitiveKt(): kotlinx.serialization.json.JsonPrimitive =
    this as kotlinx.serialization.json.JsonPrimitive

/** 取整数字段；缺失或不是数字都返回 null（不抛异常）。 */
internal fun kotlinx.serialization.json.JsonObject.intOrZero(key: String): Int? =
    (this[key] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
