package com.cocwar.next.core.platform.ocr

import cococr.CocOcr
import cococr.OcrProvider
import cococr.StarCnn
import cococr.WarFrame
import cococr.WarScanResult
import cococr.android.AndroidImage
import cococr.android.AndroidTransport
import cococr.DeepSeekProvider
import cococr.QwenProvider
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一次在线识别的最终结果。 */
sealed interface OcrOutcome {

    /** 识别完成；[WarScanResult.rows] 即导入页 CSV 数据行。 */
    data class Success(val result: WarScanResult) : OcrOutcome

    /** 两个引擎的 API Key 都没配置：引导用户去设置页。 */
    data object MissingKeys : OcrOutcome

    /** 引擎/网络失败（消息已带人话上下文，直接展示）。 */
    data class Error(val message: String) : OcrOutcome
}

/**
 * 在线识别引擎：把 ocr-kit 的 [CocOcr.fullScan] 与 App 的 Key 管理/位图/网络接起来。
 *
 * 引擎选择与 CLI 一致：两把 Key 都有 → 百炼 qwen3.5-ocr 主 + DeepSeek 兜底；
 * 只有一把 → 该引擎主、无兜底；一把都没有 → [OcrOutcome.MissingKeys]。
 */
@Singleton
class OcrEngine @Inject constructor(
    private val keyStore: OcrKeyStore,
) {

    /** 星数 CNN 权重随 ocr-kit core 一起打包；首次识别时加载一次。 */
    private val cnn: StarCnn by lazy { StarCnn.fromResource() }

    /**
     * 端到端识别一批战争截图。阻塞网络全部在 IO 线程；进度按 OCR 完成帧计数。
     *
     * @param frames 已裁剪前的原始截图（裁剪/数星在门面内部完成）。
     * @param roster 花名册 canonical 名单（用于把识别名收敛到成员身份）；可为空。
     */
    suspend fun recognizeWar(
        frames: List<WarFrame>,
        roster: List<String>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        onOcrText: (frame: String, text: String) -> Unit = { _, _ -> },
        onFallbackText: (frame: String, text: String) -> Unit = { _, _ -> },
    ): OcrOutcome = withContext(Dispatchers.IO) {
        val dashscopeKey = keyStore.load(OcrEngineKind.DASHSCOPE)
        val deepseekKey = keyStore.load(OcrEngineKind.DEEPSEEK)
        if (dashscopeKey == null && deepseekKey == null) return@withContext OcrOutcome.MissingKeys

        val transport = AndroidTransport()
        val (primary, fallback) = when {
            dashscopeKey != null && deepseekKey != null ->
                qwen(dashscopeKey, transport) to deepseek(deepseekKey, transport)
            dashscopeKey != null -> qwen(dashscopeKey, transport) to null
            else -> deepseek(deepseekKey!!, transport) to null
        }

        var done = 0
        runCatching {
            CocOcr.fullScan(
                cnn = cnn,
                provider = primary,
                frames = frames,
                roster = roster,
                encodePng = { im -> AndroidImage.pngBytes(im) },
                onOcrText = { frame, text ->
                    done++
                    onProgress(done, frames.size)
                    onOcrText(frame, text)
                },
                fallbackProvider = fallback,
                onFallbackText = onFallbackText,
            )
        }.fold(
            onSuccess = { OcrOutcome.Success(it) },
            onFailure = { e ->
                // 完整因果链进 logcat（tag=cococr）；用户可见消息带上因果链首行。
                android.util.Log.e("cococr", "fullScan failed", e)
                OcrOutcome.Error(chainOf(e) ?: e.toString())
            },
        )
    }

    /** 异常及全部 cause 串成一行，避免 detail 丢掉真正根因。 */
    private fun chainOf(e: Throwable): String? {
        val seen = mutableSetOf<Throwable>()
        val parts = mutableListOf<String>()
        var cur: Throwable? = e
        while (cur != null && seen.add(cur)) {
            parts += (cur::class.java.simpleName + ": " + (cur.message ?: "(no message)"))
            cur = cur.cause
        }
        return if (parts.size <= 1) null else parts.joinToString(" <- ")
    }

    private fun qwen(key: String, transport: cococr.OcrTransport): OcrProvider = QwenProvider(apiKey = key, transport = transport)

    private fun deepseek(key: String, transport: cococr.OcrTransport): OcrProvider = DeepSeekProvider(apiKey = key, transport = transport)
}
