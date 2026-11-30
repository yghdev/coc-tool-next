package com.cocwar.next.core.platform.capture

import cococr.TraceMontage
import cococr.TraceRow
import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.model.RecognitionTraceKind
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 把一次识别的上传行落成溯源长图（PRD FR-7.7）。
 *
 * 调用时机必须在 **Bitmap 回收之前**、OCR 循环之后：此时 [TraceRow.image] 还在内存里，
 * 拼接近乎零成本；事后再从原始截图重算既慢，又可能因算法版本变化而与当初上传的字节不一致。
 *
 * **失败不阻断识别**：本类所有对外方法都返回 null 而不抛异常——溯源图是附加能力，
 * 不能因为它失败就丢掉一次已经花钱的 OCR。
 */
@Singleton
class TraceRecorder @Inject constructor(
    private val repository: RecognitionTraceRepository,
    private val store: TraceStore,
) {

    /**
     * 生成并记录溯源图。
     *
     * @param batchId 来源截图批次；null = 无批次识别，不生成（文件名需要批次 id 才唯一）
     * @param kind 战报 / 花名册
     * @param rows 实际上传的行（按上传顺序）
     * @return 落库后的记录；任一步失败返回 null
     */
    suspend fun record(
        batchId: String?,
        kind: RecognitionTraceKind,
        rows: List<TraceRow>,
    ): RecognitionTrace? = withContext(Dispatchers.IO) {
        if (batchId.isNullOrBlank() || rows.isEmpty()) return@withContext null
        val montage = TraceMontage.compose(rows.map { it.image }) ?: return@withContext null
        val fileName = kind.wire + "_" + safeName(batchId) + ".jpg"
        val target = File(store.directory(), fileName)
        val encoded = runCatching { TraceEncoder.encodeToFile(montage, target) }.getOrNull()
            ?: return@withContext null
        val trace = runCatching {
            RecognitionTrace(
                traceId = UUID.randomUUID().toString(),
                batchId = batchId,
                kind = kind,
                fileName = fileName,
                rowCount = rows.size,
                width = encoded.width,
                height = encoded.height,
                bytes = encoded.bytes,
                createdAt = System.currentTimeMillis(),
            )
        }.getOrNull() ?: return@withContext null
        runCatching { repository.record(trace) }.getOrNull() ?: return@withContext null
        trace
    }

    /** 批次 id 可能含文件名非法字符（旧版是 `file:` 前缀），统一清洗。 */
    private fun safeName(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
}
