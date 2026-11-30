package com.cocwar.next.core.platform.ocr

import com.cocwar.next.core.platform.capture.TraceRecorder
import com.cocwar.next.domain.model.RecognitionTraceKind
import cococr.OcrTransport
import cococr.QwenProvider
import cococr.roster.RosterFrame
import cococr.roster.RosterOcrGateway
import cococr.roster.RosterOcrResponse
import cococr.roster.RosterPipeline
import cococr.roster.RosterPipelineRunner
import cococr.roster.RosterPrompts
import cococr.roster.RosterRankDedupe
import cococr.roster.RosterScanResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface RosterOcrOutcome {
    data class Success(val result: RosterScanResult) : RosterOcrOutcome
    data object MissingKeys : RosterOcrOutcome
    data class Error(val message: String) : RosterOcrOutcome
}

/**
 * 花名册截图识别：逐行裁格 → qwen 单行 OCR（只要名字+职位）→ RosterMerge 去重。
 *
 * 只使用 DashScope Key；未配置时明确提示。
 */
@Singleton
class RosterOcrEngine @Inject constructor(
    private val keyStore: OcrKeyStore,
    private val checkpointStore: WarOcrCheckpointStore,
    private val traceRecorder: TraceRecorder,
    /** HTTP 传输由 Hilt 注入（[OcrTransportModule]）：测试可替身，也避免每处 new。 */
    private val transport: OcrTransport,
) {

    fun hasCheckpoint(): Boolean = checkpointStore.hasAny(CHECKPOINT_NAMESPACE)

    fun clearCheckpoint() = checkpointStore.clear(CHECKPOINT_NAMESPACE)

    private companion object {
        /** 断点命名空间：与战报识别共用同一个 SharedPreferences 文件，必须按前缀隔离。 */
        const val CHECKPOINT_NAMESPACE: String = "roster:"
    }

    suspend fun recognize(
        frames: List<RosterFrame>,
        knownNames: List<String> = emptyList(),
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        /** 来源截图批次；非空时识别成功会生成上传行溯源图（PRD FR-7.7）。 */
        batchId: String? = null,
    ): RosterOcrOutcome = withContext(Dispatchers.IO) {
        val key = keyStore.load(OcrEngineKind.DASHSCOPE) ?: return@withContext RosterOcrOutcome.MissingKeys
        val prepared = RosterPipelineRunner.prepare(frames, RosterPipeline.NAME_CELL)
        if (prepared.requests.isEmpty()) {
            return@withContext RosterOcrOutcome.Error("没有识别到花名册行，请确认选的是花名册截图")
        }
        val provider = QwenProvider(
            apiKey = key,
            transport = transport,
            task = null,
            prompt = RosterPrompts.CELL,
        )
        // 先花一次小请求读名次 montage，再只对去重后的行做名字 OCR。
        // 失败/结果异常时自动退回全部行，不因去重丢成员。
        val deduped = runCatching {
            val montage = RosterRankDedupe.montage(prepared.requests) ?: return@runCatching null
            val rankText = provider.recognize(
                RosterPngEncoder.encode(montage),
                "rank",
                RosterPrompts.RANK,
            ).text
            RosterRankDedupe.select(
                prepared.requests,
                RosterRankDedupe.parse(rankText, prepared.requests.size),
            )
        }.getOrNull()
        val effective = if (deduped?.applied == true) {
            prepared.copy(requests = deduped.requests)
        } else {
            prepared
        }
        if (deduped != null && deduped.debug.isNotBlank()) {
            effective.frameDebug += deduped.debug
        }
        android.util.Log.d(
            "cococr-roster",
            "prepared=${prepared.requests.size} dedupeApplied=${deduped?.applied} " +
                "debug=${deduped?.debug} effective=${effective.requests.size}",
        )
        var done = 0
        val gateway = object : RosterOcrGateway {
            override fun recognize(request: cococr.roster.RosterOcrRequest, png: ByteArray): RosterOcrResponse {
                val cacheKey = "roster:" + request.id + ":" + request.kind.name
                val cached = checkpointStore.read(CHECKPOINT_NAMESPACE + cacheKey)
                if (!cached.isNullOrBlank()) {
                    done++
                    onProgress(done, effective.requests.size)
                    return RosterOcrResponse(cached, provider.id)
                }
                done++
                onProgress(done, effective.requests.size)
                var textOut = ""
                repeat(2) {
                    val result = runCatching {
                        provider.recognize(png, request.id, RosterPrompts.CELL)
                    }.getOrNull()
                    textOut = result?.text.orEmpty()
                    if (textOut.isNotBlank()) {
                        checkpointStore.write(CHECKPOINT_NAMESPACE + cacheKey, textOut)
                        return RosterOcrResponse(textOut, provider = provider.id)
                    }
                    Thread.sleep(500)
                }
                android.util.Log.w("cococr-roster", "empty OCR: ${request.id}")
                return RosterOcrResponse("", provider = provider.id)
            }
        }
        runCatching {
            RosterPipelineRunner.runPrepared(
                prepared = effective,
                gateway = gateway,
                encoder = RosterPngEncoder,
                knownNames = knownNames,
            )
        }.fold(
            onSuccess = { result ->
                android.util.Log.d("cococr-roster", "recognized rows=${result.rows.size} requests=${result.requestCount}")
                // PRD FR-7.7：把最终入库的行拼成长图留档；失败只记日志。
                runCatching {
                    traceRecorder.record(batchId, RecognitionTraceKind.ROSTER, result.uploadedRows)
                }.onFailure {
                    android.util.Log.w("cococr-roster", "trace record failed", it)
                }
                RosterOcrOutcome.Success(result)
            },
            onFailure = { e ->
                android.util.Log.e("cococr-roster", "roster recognize failed", e)
                RosterOcrOutcome.Error(e.message ?: e.toString())
            },
        )
    }
}