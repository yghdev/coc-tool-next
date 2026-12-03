package com.cocwar.next.core.platform.ocr

import com.cocwar.next.core.platform.capture.TraceRecorder
import com.cocwar.next.domain.model.RecognitionTraceKind
import cococr.CocOcr
import cococr.OcrBatch
import cococr.OcrTransport
import cococr.QwenProvider
import cococr.RowPrompts
import cococr.WarFrame
import cococr.WarOcrCheckpoint
import cococr.WarScanResult
import cococr.android.AndroidImage
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一次在线识别的最终结果。 */
sealed interface OcrOutcome {

    /** 识别完成；[WarScanResult.rows] 即导入页 CSV 数据行。 */
    data class Success(val result: WarScanResult) : OcrOutcome

    /** 未配置百炼 API Key：引导用户去设置页。 */
    data object MissingKeys : OcrOutcome

    /** 引擎/网络失败（消息已带人话上下文，直接展示）。 */
    data class Error(val message: String) : OcrOutcome

    /**
     * 识别缺行（行数少于名次跨度）：材料不全，不是故障。
     *
     * 单独一类是为了让界面给「补截哪一屏」的可执行提示；帧明细只进 logcat。
     */
    data class MissingRows(
        val found: Int,
        val span: Int,
        val minRank: Int,
        val maxRank: Int,
    ) : OcrOutcome
}

/**
 * 在线识别引擎：把 ocr-kit 的 [CocOcr.fullScanRows] 与 App 的 Key 管理/位图/网络接起来。
 *
 * 只使用百炼 DashScope Key：按行切块（JSON 行条带）。
 * 未配置 Key → [OcrOutcome.MissingKeys]。
 */
@Singleton
class OcrEngine @Inject constructor(
    private val keyStore: OcrKeyStore,
    private val checkpointStore: WarOcrCheckpointStore,
    private val traceRecorder: TraceRecorder,
    /** HTTP 传输由 Hilt 注入（[OcrTransportModule]）：测试可替身，也避免每处 new。 */
    private val transport: OcrTransport,
) {

    /**
     * 端到端识别一批战争截图。阻塞网络全部在 IO 线程；进度按 OCR 完成帧计数。
     *
     * @param frames 已裁剪前的原始截图（裁剪/数星在门面内部完成）。
     * @param roster 花名册 canonical 名单（用于把识别名收敛到成员身份）；可为空。
     * @param batchId 来源截图批次；非空时识别成功会生成上传行溯源图（PRD FR-7.7）。
     */
    suspend fun recognizeWar(
        frames: List<WarFrame>,
        roster: List<String>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        onOcrText: (frame: String, text: String) -> Unit = { _, _ -> },
        batchId: String? = null,
    ): OcrOutcome = withContext(Dispatchers.IO) {
        val dashscopeKey = keyStore.load(OcrEngineKind.DASHSCOPE)
            ?: return@withContext OcrOutcome.MissingKeys

        val startedAt = System.currentTimeMillis()
        val onFrameText: (String, String) -> Unit = { frame, text ->
            onOcrText(frame, text)
        }
        runCatching {
            // 战报截图：按行切块（每行 1536×130 条带 + JSON），避免整帧 OCR 丢行/错位。
            val rowProvider = QwenProvider(
                apiKey = dashscopeKey,
                transport = transport,
                task = null,
                prompt = RowPrompts.WAR_ROW,
            )
            CocOcr.fullScanRows(
                provider = rowProvider,
                frames = frames,
                roster = roster,
                encodePng = { im -> AndroidImage.pngBytes(im) },
                onOcrText = onFrameText,
                rankProvider = rowProvider,
                rankPrompt = RowPrompts.WAR_RANK,
                onRowProgress = onProgress,
                // 行条带请求并发：每条只上传一张 1536×130 的条带，串行发就是在等网络。
                concurrency = OcrBatch.MAX_CONCURRENCY,
                checkpoint = object : WarOcrCheckpoint {
                    override fun read(key: String): String? =
                        checkpointStore.read(CHECKPOINT_NAMESPACE + key)

                    override fun write(key: String, value: String) =
                        checkpointStore.write(CHECKPOINT_NAMESPACE + key, value)
                },
            )
        }.fold(
            onSuccess = { result ->
                val ocrMs = System.currentTimeMillis() - startedAt
                // PRD FR-7.7：把实际上传的行拼成长图留档；失败只记日志，不影响识别结果。
                val traceStartedAt = System.currentTimeMillis()
                runCatching {
                    traceRecorder.record(batchId, RecognitionTraceKind.WAR, result.uploadedRows)
                }.onFailure {
                    android.util.Log.w("cococr", "trace record failed", it)
                }
                // 分阶段耗时：识别（本地裁剪 + 并发 OCR）与溯源长图分开计，
                // 想再提速时先看这两段的占比，不靠猜。
                android.util.Log.i(
                    "cococr",
                    "war recognize done ocr=" + ocrMs + "ms trace=" +
                        (System.currentTimeMillis() - traceStartedAt) + "ms rows=" +
                        result.rows.size + " uploaded=" + result.uploadedRows.size,
                )
                OcrOutcome.Success(result)
            },
            onFailure = { e ->
                // 完整因果链进 logcat（tag=cococr）；用户可见消息带上因果链首行。
                android.util.Log.e("cococr", "fullScanRows failed", e)
                val missing = e as? CocOcr.MissingRowsException
                if (missing != null) {
                    // 缺行是材料不全：帧明细留在 logcat，界面只给「补哪一屏」。
                    OcrOutcome.MissingRows(
                        found = missing.foundRows,
                        span = missing.span,
                        minRank = missing.minRank,
                        maxRank = missing.maxRank,
                    )
                } else {
                    OcrOutcome.Error(chainOf(e) ?: e.toString())
                }
            },
        )
    }

    /** 是否存在上次未完成的识别缓存。 */
    fun hasCheckpoint(): Boolean = checkpointStore.hasAny(CHECKPOINT_NAMESPACE)

    /** 识别全成功后清空断点；失败时保留，下次从已完成的行走。 */
    fun clearCheckpoint() = checkpointStore.clear(CHECKPOINT_NAMESPACE)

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

    private companion object {
        /** 断点命名空间：与花名册识别共用同一个 SharedPreferences 文件，必须按前缀隔离。 */
        const val CHECKPOINT_NAMESPACE: String = "war:"
    }
}