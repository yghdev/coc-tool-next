package com.cocwar.next.core.platform.update

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * 更新用的最小 HTTP 客户端（PRD FR-13）。
 *
 * 与 ocr-kit 的 transport 同构：`HttpURLConnection`、无第三方依赖、带超时。
 * 只用两个方法：取一小段 JSON、把一个 APK 流式落盘。
 *
 * 三条纪律：
 * 1. **只走 https**：清单里的 `apkUrl` 已在解码层强制 https，这里再守一道；
 * 2. **不跟随非 https 跳转**：`HttpURLConnection` 默认跟随，但会把 http 跳转也跟过去，
 *    所以手动处理跳转并校验协议；
 * 3. 不发送任何本机信息：没有 UA 自定义、没有设备标识、没有 cookie。
 */
internal class HttpUpdateClient(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 15_000,
) {

    /** 取文本（清单）。非 2xx 或超时抛 [IOException]，由调用方翻成「网络失败」。 */
    fun getText(url: String): String {
        requireHttps(url)
        var target = url
        repeat(MAX_REDIRECTS) {
            val conn = open(target)
            try {
                val status = conn.responseCode
                if (status in 300..399) {
                    target = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                    requireHttps(target)
                    return@repeat
                }
                if (status !in 200..299) throw HttpStatusException(status)
                return conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    /**
     * 流式下载到 [destination]，每写入一块回调一次累计字节数。
     *
     * @param onProgress 已下载字节数（UI 在主线程消费，这里在 IO 线程回调）
     * @param isCancelled 返回 true 时中止并抛 [DownloadCancelledException]
     */
    fun download(
        url: String,
        destination: File,
        onProgress: (Long) -> Unit,
        isCancelled: () -> Boolean,
    ) {
        requireHttps(url)
        destination.parentFile?.mkdirs()
        var target = url
        repeat(MAX_REDIRECTS) {
            val conn = open(target)
            try {
                val status = conn.responseCode
                if (status in 300..399) {
                    // GitHub 的 releases/download 资产会 302 到 objects.githubusercontent.com；
                    // 只跟随 https 跳转，别把明文地址也跟过去。
                    target = conn.getHeaderField("Location") ?: throw IOException("redirect without location")
                    requireHttps(target)
                    return@repeat
                }
                if (status !in 200..299) throw HttpStatusException(status)
                var written = 0L
                conn.inputStream.use { input ->
                    destination.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            if (isCancelled()) throw DownloadCancelledException()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            written += read
                            onProgress(written)
                        }
                    }
                }
                return
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    private fun open(url: String): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = connectTimeoutMs
        conn.readTimeout = readTimeoutMs
        // 清单是 JSON，APK 是二进制；两者都不该被透明压缩干扰长度校验。
        conn.setRequestProperty("Accept-Encoding", "identity")
        conn.instanceFollowRedirects = false
        return conn
    }

    private fun requireHttps(url: String) {
        if (!url.startsWith("https://", ignoreCase = true)) throw IOException("not https")
    }

    private companion object {
        const val MAX_REDIRECTS = 3
    }
}

/** 下载被用户取消：与网络失败区分开，界面上是「已取消」而不是报错。 */
internal class DownloadCancelledException : IOException("cancelled")

/**
 * 服务器返回了非 2xx 状态码。
 *
 * 保留状态码是为了把「这个渠道还没有清单（404）」与普通网络故障分开：
 * 前者是预期状态，后者才该提示用户检查网络。
 */
internal class HttpStatusException(val statusCode: Int) : IOException("http " + statusCode)
