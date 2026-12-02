package cococr.jvm

import cococr.OcrApiException
import cococr.OcrBatch
import cococr.OcrProvider
import cococr.OcrText
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 并发批处理的三条纪律：顺序可复现、真的并发、只对限流/抖动重试。
 *
 * 顺序是硬要求：合并、聚类、溯源长图全都按提交顺序消费结果，顺序一变，
 * 同样的截图就可能合并出不同的行。
 */
class OcrBatchTest {

    private fun provider(
        calls: MutableList<String> = Collections.synchronizedList(ArrayList()),
        delayMs: Long = 0,
        failFirst: Int = 0,
    ): OcrProvider = object : OcrProvider {
        override val id = "fake-batch"
        private val failures = AtomicInteger(0)
        override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")
        override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
            calls += name
            if (delayMs > 0) Thread.sleep(delayMs)
            if (failures.getAndIncrement() < failFirst) {
                throw OcrApiException("qwen HTTP 429", 429, "rate limited")
            }
            return OcrText("text-" + name, "stop", 200, 0, 4)
        }
    }

    @Test
    fun resultsFollowSubmissionOrder() {
        val items = (0 until 20).toList()
        val texts = OcrBatch.recognizeAll(
            provider = provider(),
            items = items,
            png = { ByteArray(1) },
            tag = { "row" + it },
            prompt = "",
            concurrency = 4,
        )
        assertEquals(items.map { "text-row" + it }, texts, "并发结果的顺序必须等于提交顺序")
    }

    @Test
    fun actuallyRunsInParallel() {
        val items = (0 until 8).toList()
        val started = System.currentTimeMillis()
        OcrBatch.recognizeAll(
            provider = provider(delayMs = 150),
            items = items,
            png = { ByteArray(1) },
            tag = { "row" + it },
            prompt = "",
            concurrency = 4,
        )
        val elapsed = System.currentTimeMillis() - started
        // 串行需要 8×150=1200ms；4 路并发应在 600ms 以内（留足 CI 抖动余量）。
        assertTrue(elapsed < 900, "并发没有生效，耗时 " + elapsed + "ms")
    }

    @Test
    fun retriesRateLimitedRequestsOnly() {
        val calls = Collections.synchronizedList(ArrayList<String>())
        val texts = OcrBatch.recognizeAll(
            provider = provider(calls = calls, failFirst = 2),
            items = listOf(0),
            png = { ByteArray(1) },
            tag = { "row" + it },
            prompt = "",
            concurrency = 1,
        )
        assertEquals(listOf("text-row0"), texts)
        assertEquals(3, calls.size, "429 应重试到成功")
    }

    @Test
    fun propagatesNonRetryableErrors() {
        val failing = object : OcrProvider {
            override val id = "fake-fail"
            override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")
            override fun recognize(png: ByteArray, name: String, prompt: String): OcrText =
                throw OcrApiException("qwen HTTP 400", 400, "bad request")
        }
        val calls = AtomicInteger()
        val thrown = runCatching {
            OcrBatch.recognizeAll(
                provider = object : OcrProvider by failing {
                    override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
                        calls.incrementAndGet()
                        return failing.recognize(png, name, prompt)
                    }
                },
                items = listOf(0, 1),
                png = { ByteArray(1) },
                tag = { "row" + it },
                prompt = "",
                concurrency = 2,
            )
        }.exceptionOrNull()
        assertTrue(thrown is OcrApiException, "400 必须原样抛出，实际 " + thrown)
        assertTrue(calls.get() <= 2, "400 不应重试，实际调用 " + calls.get() + " 次")
    }
}
