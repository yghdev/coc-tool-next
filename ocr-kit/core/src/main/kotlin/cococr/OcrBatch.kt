package cococr

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 一批互相独立的行条带的并发识别。
 *
 * 为什么需要它：战报识别曾经是一条一条串行发请求——38 条完整行 × 每次 1.5 秒 ≈ 一分钟，
 * 而每条请求只上传一张 1536×130 的条带、彼此毫无依赖，串行纯属浪费。
 * 这里用固定大小的线程池把请求压满，**结果仍按提交顺序收集**，
 * 因此合并、聚类、溯源长图的输入顺序与串行版本完全一致（可复现）。
 *
 * 两条纪律：
 * - 只对 429 / 5xx 重试（上游限流与抖动），其它错误立即抛出，不把 400 也重试三遍；
 * - 并发数有上限，不因批次变大而无限加线程。
 */
object OcrBatch {

    /**
     * 并发上限：再多也只会撞上游限流，真机上一次最多 60 条行条带。
     *
     * 实测（MuMu，38 条条带，DashScope qwen3.5-ocr）：8 路 ≈ 9.6–10.4 s，
     * 12 路 ≈ 7.6–9.0 s，16 路 ≈ 9.2 s 且波动变大（单请求耗时从 56 s 涨到 68 s 累计）。
     * 12 路是拐点，再往上只是把限流排队时间换成更长的单请求。
     */
    const val MAX_CONCURRENCY: Int = 12

    /** 单条请求最多尝试几次（含首次）。 */
    private const val MAX_ATTEMPTS: Int = 3

    /** 重试退避基数（毫秒），第 n 次重试等 n 倍。 */
    private const val BACKOFF_MS: Long = 600

    /**
     * 并发识别 [items]，返回与 [items] 一一对应的文本（顺序即提交顺序）。
     *
     * @param png 把一项编码成 PNG 字节（编码在**工作线程**里做，避免主线程阻塞）
     * @param tag 日志/溯源用的标识
     * @param concurrency ≤1 时完全串行（旧行为，测试用）
     * @param onResult 每完成一项回调一次（可能在任意工作线程），用于写断点
     * @param onComplete 每完成一项回调 (已完成数, 总数)，用于进度条
     */
    fun <T> recognizeAll(
        provider: OcrProvider,
        items: List<T>,
        png: (T) -> ByteArray,
        tag: (T) -> String,
        prompt: String,
        concurrency: Int,
        onResult: (T, String) -> Unit = { _, _ -> },
        onComplete: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<String> {
        if (items.isEmpty()) return emptyList()
        val total = items.size
        val results = arrayOfNulls<String>(total)
        val done = AtomicInteger()
        val workers = concurrency.coerceIn(1, minOf(total, MAX_CONCURRENCY))
        if (workers <= 1) {
            for (index in items.indices) {
                val item = items[index]
                val text = recognizeWithRetry(provider, png(item), tag(item), prompt)
                results[index] = text
                onResult(item, text)
                onComplete(done.incrementAndGet(), total)
            }
            return results.map { it!! }
        }
        val pool = Executors.newFixedThreadPool(workers) { runnable ->
            Thread(runnable, "ocr-batch").apply { isDaemon = true }
        }
        val futures = ArrayList<Future<String>>(total)
        try {
            for (index in items.indices) {
                val item = items[index]
                futures += pool.submit(
                    Callable {
                        val text = recognizeWithRetry(provider, png(item), tag(item), prompt)
                        results[index] = text
                        onResult(item, text)
                        onComplete(done.incrementAndGet(), total)
                        text
                    },
                )
            }
            for (future in futures) future.get()
        } catch (e: ExecutionException) {
            // 一条失败就整批停：继续跑只会把已经花掉的钱变成一堆用不上的结果。
            futures.forEach { it.cancel(true) }
            throw e.cause ?: e
        } finally {
            pool.shutdownNow()
            pool.awaitTermination(5, TimeUnit.SECONDS)
        }
        return results.map { it!! }
    }

    /** 带限流/抖动重试的单次识别。 */
    private fun recognizeWithRetry(
        provider: OcrProvider,
        png: ByteArray,
        tag: String,
        prompt: String,
    ): String {
        var attempt = 1
        while (true) {
            try {
                return provider.recognize(png, tag, prompt).text
            } catch (e: OcrApiException) {
                val retryable = e.status == 429 || e.status >= 500
                if (!retryable || attempt >= MAX_ATTEMPTS) throw e
                Thread.sleep(BACKOFF_MS * attempt)
                attempt++
            }
        }
    }
}
