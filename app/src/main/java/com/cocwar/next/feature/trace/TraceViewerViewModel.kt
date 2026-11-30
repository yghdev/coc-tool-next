package com.cocwar.next.feature.trace

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 溯源图查看页状态。 */
sealed interface TraceViewerUiState {

    data object Loading : TraceViewerUiState

    /** 索引行在、但图片文件已被清理（或索引本身不存在）。 */
    data object Missing : TraceViewerUiState

    /** 可展示：[path] 是解码用的绝对路径。 */
    data class Content(val trace: RecognitionTrace, val path: String) : TraceViewerUiState
}

/**
 * 溯源图查看页（PRD FR-7.7）。
 *
 * 两种进入方式都收敛到这里：按批次（识别刚完成）或按战报（事后回查）。
 * 索引行与文件缺一不可——只有索引没有文件时显示空态，不能白屏或崩溃。
 */
@HiltViewModel
class TraceViewerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: RecognitionTraceRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<TraceViewerUiState>(TraceViewerUiState.Loading)
    val state: StateFlow<TraceViewerUiState> = _state.asStateFlow()

    init {
        val batchId: String? = savedStateHandle["batchId"]
        val eventId: String? = savedStateHandle["eventId"]
        val traceId: String? = savedStateHandle["traceId"]
        viewModelScope.launch {
            val trace = runCatching {
                when {
                    traceId != null -> repository.get(traceId)
                    batchId != null -> repository.getByBatch(batchId)
                    eventId != null -> repository.getByEvent(eventId)
                    else -> null
                }
            }.getOrNull()
            val path = trace?.let { runCatching { repository.filePathOf(it) }.getOrNull() }
            _state.value = if (trace == null || path == null) {
                TraceViewerUiState.Missing
            } else {
                TraceViewerUiState.Content(trace, path)
            }
        }
    }
}
