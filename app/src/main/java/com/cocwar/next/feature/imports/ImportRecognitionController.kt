package com.cocwar.next.feature.imports

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import com.cocwar.next.core.platform.ocr.OcrEngine
import com.cocwar.next.core.platform.ocr.OcrOutcome
import com.cocwar.next.domain.repository.RosterRepository
import cococr.CocOcr
import cococr.WarFrame
import cococr.android.AndroidImage
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 识别协作者的可见状态；null = 空闲（不在识别）。 */
sealed interface RecognitionUi {

    /** [done] 已完成 OCR 的帧数（含兜底重识别帧），[total] 帧总数。 */
    data class Running(val done: Int, val total: Int, val resumed: Boolean = false) : RecognitionUi

    /** 失败就地展示；识别不产生任何数据。 */
    data class Failure(val reason: RecognitionFailure) : RecognitionUi
}

/** 识别失败类型；文案映射在界面层。 */
sealed interface RecognitionFailure {

    /** 还没配置任何 API Key。 */
    data object MissingKeys : RecognitionFailure

    /** 截图读不出来（文件被清理 / 解码失败）。 */
    data class ReadFrame(val fileName: String) : RecognitionFailure

    /** 批次里没有可识别的截图。 */
    data object NoFrames : RecognitionFailure

    /** 引擎/网络失败。 */
    data class Network(val detail: String) : RecognitionFailure

    /**
     * 识别缺行：切出来/聚类出的行数少于名次跨度。
     *
     * 单独一类，是因为它**不是故障而是材料不全**：用户补截缺的那一屏就能成功，
     * 所以界面要给可执行的一句话，而不是把异常原文与帧明细糊在页面上。
     */
    data class MissingRows(
        /** 实际得到的成员行数。 */
        val found: Int,
        /** 名次跨度（最大名次 − 最小名次 + 1）。 */
        val span: Int,
        val minRank: Int,
        val maxRank: Int,
    ) : RecognitionFailure
}

/** 识别成功回执；只把 CSV 文本交给 ViewModel，错误走 [RecognitionUi.Failure]。 */
sealed interface RecognitionOutcome {
    data class Success(val csvText: String) : RecognitionOutcome
}

/**
 * 导入页「在 App 内识别」协作者（PRD FR-7）：整批截图 → 云端 OCR → CSV 文本。
 *
 * 职责：读图（IO）→ 调 [OcrEngine] → 组 CSV 文本；解析/预览/保存完全复用
 * 既有 CSV 链路——成功回执由 [onFinished] 交给 ViewModel 填进输入框。
 * 失败不抛异常：状态就地发布在 [state]，不产出任何数据。
 */
class ImportRecognitionController @Inject constructor(
    private val engine: OcrEngine,
    private val gallery: ScreenshotGallery,
    private val rosterRepository: RosterRepository,
    private val scope: CoroutineScope,
    private val onFinished: (RecognitionOutcome) -> Unit,
) {

    private val _state = MutableStateFlow<RecognitionUi?>(null)

    /** 当前识别状态；null = 空闲。 */
    val state: StateFlow<RecognitionUi?> = _state.asStateFlow()

    private var job: Job? = null

    /** 开始识别整批截图；已在识别中时忽略重复点击。 */
    fun start(fileNames: List<String>, batchId: String? = null) {
        if (job?.isActive == true) return
        if (fileNames.isEmpty()) {
            _state.value = RecognitionUi.Failure(RecognitionFailure.NoFrames)
            return
        }
        job = scope.launch { run(fileNames, batchId) }
    }

    /** 清掉失败提示（回到空闲）。 */
    fun dismiss() {
        if (job?.isActive != true) _state.value = null
    }

    /**
     * 用户主动中止识别（返回 / 切页 / 点「停止」）。
     *
     * 取消协程只是第一步：底层 HTTP 是阻塞读，真正的止损点是循环里的
     * `ensureActive()`（见 ocr-kit 的回调）与 `OcrTransport` 的超时设置，
     * 因此这里同时把状态收回空闲，避免界面停在「识别中」再也没法重开。
     */
    fun cancel() {
        job?.cancel()
        job = null
        _state.value = null
    }

    /** @param batchId 来源截图批次；识别成功时据此生成上传行溯源图（PRD FR-7.7）。 */
    private suspend fun run(fileNames: List<String>, batchId: String?) {
        val resumed = engine.hasCheckpoint()
        _state.value = RecognitionUi.Running(0, 0, resumed)
        val roster = runCatching {
            rosterRepository.observeRoster().first().map { it.member.canonicalName }
        }.getOrDefault(emptyList())

        val bitmaps = ArrayList<Bitmap>(fileNames.size)
        val frames = ArrayList<WarFrame>(fileNames.size)
        for (name in fileNames) {
            val bmp = decodeFrame(name)
            if (bmp == null) {
                bitmaps.forEach { it.recycle() }
                _state.value = RecognitionUi.Failure(RecognitionFailure.ReadFrame(name))
                return
            }
            bitmaps.add(bmp)
            frames.add(WarFrame(name, AndroidImage(bmp)))
        }

        val outcome = engine.recognizeWar(
            frames = frames,
            roster = roster,
            onProgress = { done, total -> _state.value = RecognitionUi.Running(done, total, resumed) },
            batchId = batchId,
        )
        bitmaps.forEach { it.recycle() }
        when (outcome) {
            is OcrOutcome.Success -> {
                engine.clearCheckpoint()
                _state.value = null
                onFinished(RecognitionOutcome.Success(buildWarCsv(outcome.result)))
            }
            OcrOutcome.MissingKeys -> _state.value = RecognitionUi.Failure(RecognitionFailure.MissingKeys)
            is OcrOutcome.Error -> _state.value = RecognitionUi.Failure(RecognitionFailure.Network(outcome.message))
            is OcrOutcome.MissingRows -> _state.value = RecognitionUi.Failure(
                RecognitionFailure.MissingRows(
                    found = outcome.found,
                    span = outcome.span,
                    minRank = outcome.minRank,
                    maxRank = outcome.maxRank,
                ),
            )
        }
    }

    private suspend fun decodeFrame(fileName: String): Bitmap? = withContext(Dispatchers.IO) {
        val path = gallery.absolutePath(fileName) ?: return@withContext null
        BitmapFactory.decodeFile(
            path,
            BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 },
        )
    }
}

/** WarScanResult → 导入页 CSV 文本（表头 + RFC4180 转义数据行，CRLF 行尾）。 */
internal fun buildWarCsv(result: cococr.WarScanResult): String = buildString {
    append(CocOcr.CSV_HEADER)
    append("\r\n")
    result.rows.forEach { row ->
        append(row.joinToString(",") { CocOcr.csvField(it) })
        append("\r\n")
    }
}