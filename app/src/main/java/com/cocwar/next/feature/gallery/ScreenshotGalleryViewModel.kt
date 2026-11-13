package com.cocwar.next.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 图库状态：列表 + 是否加载中。截图少且本地，不需要分页。 */
data class ScreenshotGalleryUiState(
    val entries: List<ScreenshotEntry> = emptyList(),
    val loading: Boolean = true,
) {
    /** 按「一次滚动截屏」分组，最新批次在前。 */
    val groups: List<ScreenshotGroup> get() = ScreenshotGrouping.group(entries)
}

/**
 * 截图图库（PRD FR-11.5）。
 *
 * 只做「列出 / 删除 / 取路径」三件事，文件读写在 [ScreenshotGallery] 里，
 * 界面不碰 File，也不做日期分组的业务判断以外的计算。
 */
@HiltViewModel
class ScreenshotGalleryViewModel @Inject constructor(
    private val gallery: ScreenshotGallery,
) : ViewModel() {

    private val _state = MutableStateFlow(ScreenshotGalleryUiState())
    val state: StateFlow<ScreenshotGalleryUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            val entries = runCatching { gallery.list() }.getOrDefault(emptyList())
            _state.value = ScreenshotGalleryUiState(entries = entries, loading = false)
        }
    }

    fun delete(fileName: String) {
        viewModelScope.launch {
            gallery.delete(fileName)
            refresh()
        }
    }

    /** 全屏查看用的绝对路径；文件名非法或文件已删返回 null。 */
    fun imagePath(fileName: String): String? = gallery.absolutePath(fileName)
}
