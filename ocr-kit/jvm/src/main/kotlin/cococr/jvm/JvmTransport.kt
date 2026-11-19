package cococr.jvm

import cococr.OcrHttpRequest
import cococr.OcrHttpResponse
import cococr.OcrTransport
import java.net.HttpURLConnection
import java.net.URL

/** JVM 传输实现：HttpURLConnection，无第三方依赖。 */
class JvmTransport : OcrTransport {
    override fun post(request: OcrHttpRequest): OcrHttpResponse {
        val conn = URL(request.url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = request.connectTimeoutMs
        conn.readTimeout = request.readTimeoutMs
        conn.doOutput = true
        for ((k, v) in request.headers) conn.setRequestProperty(k, v)
        try {
            conn.outputStream.use { it.write(request.body) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.readBytes()?.toString(Charsets.UTF_8) ?: ""
            return OcrHttpResponse(status, text)
        } finally {
            conn.disconnect()
        }
    }
}
