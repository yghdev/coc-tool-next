package cococr.android

import cococr.OcrHttpRequest
import cococr.OcrHttpResponse
import cococr.OcrTransport
import java.net.HttpURLConnection
import java.net.URL

/** Android 端 HTTP transport：与 JvmTransport 同构（HttpURLConnection）。 */
class AndroidTransport : OcrTransport {
    override fun post(req: OcrHttpRequest): OcrHttpResponse {
        val conn = URL(req.url).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = req.connectTimeoutMs
        conn.readTimeout = req.readTimeoutMs
        conn.doOutput = true
        for ((k, v) in req.headers) conn.setRequestProperty(k, v)
        conn.outputStream.use { it.write(req.body) }
        val status = conn.responseCode
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.readBytes()?.toString(Charsets.UTF_8) ?: ""
        return OcrHttpResponse(status, text)
    }
}
