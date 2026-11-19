package cococr

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * DeepSeek tools/ocr（text_recognition）。备选引擎。
 * 成功条件复刻 verify_ocr.ocr_live：status==200 且 text 非空且 finish!=length；
 * 401/403 直接失败；其余按 attempt 退避重试（≤3 次）。
 */
class DeepSeekProvider(
    private val apiKey: String,
    private val transport: OcrTransport,
    private val maxAttempts: Int = 3,
) : OcrProvider {
    override val id = "deepseek"

    companion object {
        const val URL = "https://api.deepseek.com/v1/tools/ocr"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }

    override fun recognize(png: ByteArray, name: String): OcrText {
        var lastErr: Exception? = null
        for (attempt in 1..maxAttempts) {
            val result = recognizeOnce(png, name, attempt)
            val (text, resp, elapsed, finish) = result
            if (resp.status == 401 || resp.status == 403) {
                throw OcrApiException("deepseek HTTP " + resp.status + "（key 无效）", resp.status, resp.bodyText.take(400))
            }
            if (resp.status == 200 && text.isNotBlank() && finish != "length") {
                return OcrText(text, finish, resp.status, elapsed, text.length)
            }
            lastErr = OcrApiException(
                "deepseek attempt " + attempt + " 不完整（status=" + resp.status + " finish=" + finish + " chars=" + text.length + "）",
                resp.status, resp.bodyText.take(400),
            )
            if (attempt < maxAttempts) {
                try { Thread.sleep(1000L * attempt) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
            }
        }
        throw lastErr!!
    }

    /** 一次请求。返回 (text, resp, elapsed, finish)。 */
    private fun recognizeOnce(png: ByteArray, name: String, attempt: Int): Ret {
        val started = System.currentTimeMillis()
        val boundary = "----cococr" + java.util.UUID.randomUUID().toString().replace("-", "")
        val mime = if (name.endsWith(".jpg") || name.endsWith(".jpeg")) "image/jpeg" else "image/png"
        val out = java.io.ByteArrayOutputStream()
        val utf8 = Charsets.UTF_8
        fun part(name_: String, value: String) {
            out.write(("--" + boundary + "\r\n").toByteArray(utf8))
            out.write(("Content-Disposition: form-data; name=\"" + name_ + "\"\r\n\r\n").toByteArray(utf8))
            out.write(value.toByteArray(utf8))
            out.write("\r\n".toByteArray(utf8))
        }
        part("purpose", "text_recognition")
        out.write(("--" + boundary + "\r\n").toByteArray(utf8))
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + name + "\"\r\n").toByteArray(utf8))
        out.write(("Content-Type: " + mime + "\r\n\r\n").toByteArray(utf8))
        out.write(png)
        out.write("\r\n".toByteArray(utf8))
        out.write(("--" + boundary + "--\r\n").toByteArray(utf8))

        val req = OcrHttpRequest(
            url = URL,
            headers = mapOf(
                "Authorization" to ("Bearer " + apiKey),
                "Content-Type" to ("multipart/form-data; boundary=" + boundary),
            ),
            body = out.toByteArray(),
        )
        val resp = transport.post(req)
        val elapsed = System.currentTimeMillis() - started
        var text = ""
        var finish: String? = null
        if (resp.status == 200) {
            try {
                val root = json.parseToJsonElement(resp.bodyText.trimStart()).jsonObjectKt()
                val page = root["pages"]?.jsonArrayKt()?.firstOrNull()?.jsonObjectKt()
                if (page != null) {
                    text = page["text"]?.jsonPrimitiveKt()?.content ?: ""
                    finish = page["finish_reason"]?.let {
                        if (it is kotlinx.serialization.json.JsonNull) null else it.jsonPrimitiveKt().content
                    }
                }
            } catch (e: Exception) {
                throw OcrApiException("deepseek 响应解析失败: " + e.message, resp.status, resp.bodyText.take(400))
            }
        }
        return Ret(text, resp, elapsed, finish)
    }

    private data class Ret(val text: String, val resp: OcrHttpResponse, val elapsed: Long, val finish: String?)
}
