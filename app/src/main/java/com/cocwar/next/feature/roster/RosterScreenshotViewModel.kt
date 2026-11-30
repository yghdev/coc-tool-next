package com.cocwar.next.feature.roster

import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import com.cocwar.next.core.platform.capture.ScreenshotKindBackfill
import com.cocwar.next.core.platform.ocr.RosterOcrEngine
import com.cocwar.next.core.platform.ocr.RosterOcrOutcome
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import cococr.android.AndroidImage
import cococr.roster.RosterFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 花名册页的截图识别协作者：选 ROSTER 批次 → qwen 逐行识别 → 交给批量更新文本链路。 */
@HiltViewModel
class RosterScreenshotViewModel @Inject constructor(
    private val gallery: ScreenshotGallery,
    private val indexRepository: ScreenshotIndexRepository,
    private val rosterOcrEngine: RosterOcrEngine,
    private val rosterRepository: RosterRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(RosterScreenshotUiState())
    val state: StateFlow<RosterScreenshotUiState> = _state.asStateFlow()

    fun openPicker() {
        if (_state.value.recognition is RosterRecognitionUi.Running) return
        viewModelScope.launch {
            val entries = runCatching { gallery.list() }.getOrNull() ?: return@launch
            val kinds = runCatching {
                ScreenshotKindBackfill.ensureKinds(entries, gallery, indexRepository)
            }.getOrElse {
                runCatching { indexRepository.observeAll().first() }
                    .getOrDefault(emptyList())
                    .associate { it.batchId to it.kind }
            }
            val batches = ScreenshotGrouping.group(entries)
                .filter { kinds[it.groupId] == ScreenshotKind.ROSTER }
                .map {
                    RosterScreenshotBatch(
                        groupId = it.groupId,
                        frames = it.entries.map { entry -> entry.fileName },
                        capturedAtMillis = it.capturedAtMillis,
                    )
                }
            _state.update { it.copy(pickerVisible = true, batches = batches, error = null) }
        }
    }

    fun closePicker() {
        _state.update { it.copy(pickerVisible = false) }
    }

    fun recognize(batch: RosterScreenshotBatch) {
        if (_state.value.recognition is RosterRecognitionUi.Running) return
        val resumed = rosterOcrEngine.hasCheckpoint()
        _state.update {
            it.copy(
                pickerVisible = false,
                recognition = RosterRecognitionUi.Running(0, 0, resumed),
                error = null,
                recognizedText = null,
                recognizedBatchId = null,
            )
        }
        viewModelScope.launch {
            var frames: List<RosterFrame> = emptyList()
            try {
                frames = withContext(Dispatchers.IO) { decodeFrames(batch) }
                if (frames.isEmpty()) {
                    fail("截图读取失败，请重新截取花名册")
                    return@launch
                }
                val knownNames = runCatching {
                    rosterRepository.observeRoster().first().map { it.member.canonicalName }
                }.getOrDefault(emptyList())
                val outcome = rosterOcrEngine.recognize(
                    frames = frames,
                    knownNames = knownNames,
                    onProgress = { done, total ->
                        _state.update {
                            it.copy(recognition = RosterRecognitionUi.Running(done, total, resumed))
                        }
                    },
                    // PRD FR-7.7：溯源图按批次落盘，批次 id 就是分组 id。
                    batchId = batch.groupId,
                )
                when (outcome) {
                    is RosterOcrOutcome.Success -> {
                        val text = RosterBatchText.fromRows(outcome.result.rows)
                        if (text.isBlank()) {
                            fail("没有识别出成员名字")
                        } else {
                            rosterOcrEngine.clearCheckpoint()
                            _state.update {
                                it.copy(recognition = null, error = null, recognizedText = text, recognizedBatchId = batch.groupId)
                            }
                        }
                    }
                    RosterOcrOutcome.MissingKeys -> fail("未配置百炼 Key，请先到设置页填写")
                    is RosterOcrOutcome.Error -> fail(outcome.message)
                }
            } catch (e: Exception) {
                android.util.Log.e("cococr-roster", "recognize failed", e)
                fail(e.message ?: e.toString())
            } finally {
                frames.forEach { (it.image as? AndroidImage)?.recycle() }
            }
        }
    }

    fun consumeRecognizedText() {
        _state.update { it.copy(recognizedText = null, recognizedBatchId = null) }
    }

    private fun decodeFrames(batch: RosterScreenshotBatch): List<RosterFrame> = batch.frames.mapNotNull { name ->
        val path = gallery.absolutePath(name) ?: return@mapNotNull null
        val bitmap = BitmapFactory.decodeFile(path) ?: return@mapNotNull null
        RosterFrame(name, AndroidImage(bitmap))
    }

    private fun fail(message: String) {
        _state.update { it.copy(recognition = RosterRecognitionUi.Failed(message), error = message) }
    }
}