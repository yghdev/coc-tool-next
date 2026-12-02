package cococr

/**
 * Provider 层核心抽象：HTTP 传输由平台注入（JVM 用 HttpURLConnection，Android 可换实现）。
 * 所有字节/文本均为纯 Kotlin，无平台依赖。
 */

/** 平台无关的 HTTP 请求。body 为原始字节，content-type 在 headers 里。 */
class OcrHttpRequest(
    val url: String,
    val headers: Map<String, String>,
    val body: ByteArray,
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 180_000,
)

class OcrHttpResponse(val status: Int, val bodyText: String)

/** 平台注入的传输实现（需线程安全）。 */
interface OcrTransport {
    fun post(request: OcrHttpRequest): OcrHttpResponse
}

class OcrApiException(message: String, val status: Int, val body: String? = null) : Exception(message)

/** 单次识别结果。finishReason 为上游给出的结束原因（DeepSeek: length/stop；qwen: stop）。 */
class OcrText(
    val text: String,
    val finishReason: String?,
    val status: Int,
    val elapsedMs: Long,
    val chars: Int,
    /** 上游返回的计费用量；引擎没给就是 0（不参与任何业务判断，只用于费用估算）。 */
    val inputTokens: Int = 0,
    val outputTokens: Int = 0,
)

/** OCR 引擎接口：输入 PNG 字节，输出识别文本。 */
interface OcrProvider {
    /** 引擎标识（用于日志/来源标记）。 */
    val id: String

    fun recognize(png: ByteArray, name: String): OcrText

    /**
     * 带提示词的识别（按行切块用）。默认忽略提示词，保持旧 provider 行为不变；
     * 支持自定义提示词的引擎（QwenProvider）覆盖本方法。
     */
    fun recognize(png: ByteArray, name: String, prompt: String): OcrText = recognize(png, name)
}
