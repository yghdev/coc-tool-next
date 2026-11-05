package com.cocwar.next.data.cloud

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一次 HTTP 响应（状态码 + 文本 body）。 */
data class CloudHttpResponse(val status: Int, val body: String)

/**
 * 云通道的 HTTP 传输抽象（M4）。
 *
 * 抽出接口的目的：协议适配、URL 推导、错误映射都能在 JVM 单测里用 fake 传输验证，
 * 不需要真实网络（本产品运行期只允许用户主动发起的云 OCR 请求，测试不联网）。
 *
 * 实现必须**不打印 URL 查询串/请求头/请求体**（可能含 API Key 或用户图片数据）。
 */
interface CloudHttpTransport {

    suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): CloudHttpResponse

    suspend fun get(url: String, headers: Map<String, String>): CloudHttpResponse
}

/**
 * 基于 [HttpURLConnection] 的生产实现。
 *
 * - 超时 120s（大模型识别多张截图可能很慢，PRD M4 云端通道）；
 * - 任何网络异常统一抛 [IOException]，由上层映射为 `CloudErrorKind.NETWORK`；
 * - 不记录任何日志，避免 API Key / 请求体泄露。
 */
@Singleton
class HttpUrlConnectionTransport @Inject constructor() : CloudHttpTransport {

    override suspend fun post(
        url: String,
        headers: Map<String, String>,
        body: ByteArray,
    ): CloudHttpResponse = execute("POST", url, headers, body)

    override suspend fun get(url: String, headers: Map<String, String>): CloudHttpResponse =
        execute("GET", url, headers, null)

    private suspend fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
    ): CloudHttpResponse = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.doInput = true
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { output -> output.write(body) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            CloudHttpResponse(status = status, body = text)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        /** 云端多图识别可能需要较长时间；与 PRD M4 云端通道的体验目标一致。 */
        const val TIMEOUT_MS: Int = 120_000
    }
}
