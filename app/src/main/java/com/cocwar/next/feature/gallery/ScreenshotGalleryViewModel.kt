package com.cocwar.next.feature.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.platform.capture.ScreenshotCleanup
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import com.cocwar.next.core.platform.capture.ScreenshotKindBackfill
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import com.cocwar.next.domain.repository.ScreenshotRetentionSettings
import com.cocwar.next.domain.repository.WarEventRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 图库状态：列表 + 是否加载中。截图少且本地，不需要分页。 */
data class ScreenshotGalleryUiState(
    val entries: List<ScreenshotEntry> = emptyList(),
    val kinds: Map<String, ScreenshotKind> = emptyMap(),
    val filter: ScreenshotKind? = null,
    val loading: Boolean = true,
    /** 读取失败原因；非空时界面显示错误态而不是「还没有截图」空态。 */
    val errorMessage: String? = null,
) {
    /** 按「一次滚动截屏」分组，最新批次在前；按类型筛选。 */
    val groups: List<ScreenshotGroup>
        get() = ScreenshotGrouping.group(entries)
            .filter { filter == null || kindOf(it) == filter }

    fun kindOf(group: ScreenshotGroup): ScreenshotKind =
        kinds[group.groupId] ?: ScreenshotKind.UNKNOWN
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
    private val indexRepository: ScreenshotIndexRepository,
    private val cleanup: ScreenshotCleanup,
    private val settingsDataStore: ScreenshotRetentionSettings,
    private val warEventRepository: WarEventRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(ScreenshotGalleryUiState())
    val state: StateFlow<ScreenshotGalleryUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true)
            // PRD FR-11.8：进图库先按保留期清一次已导入批次的截图，再读列表。
            runCatching { runCleanup() }
            val entries = runCatching { gallery.list() }.getOrElse { throwable ->
                // 读失败必须显示错误态：伪装成空态会让用户以为截图被删了（spec §9）。
                _state.value = _state.value.copy(
                    loading = false,
                    errorMessage = throwable.message ?: "读取截图失败",
                )
                return@launch
            }
            // 升级前的截图没有索引行；读取时按前 3 帧补分类，避免选择器直接看不到。
            val kinds = runCatching {
                ScreenshotKindBackfill.ensureKinds(entries, gallery, indexRepository)
            }.getOrElse {
                runCatching { indexRepository.observeAll().first() }
                    .getOrDefault(emptyList())
                    .associate { it.batchId to it.kind }
            }
            val batchIds = ScreenshotGrouping.group(entries).map { it.groupId }.toSet()
            runCatching { indexRepository.prune(batchIds) }
            _state.value = _state.value.copy(
                entries = entries,
                kinds = kinds,
                loading = false,
                errorMessage = null,
            )
        }
    }

    fun delete(fileName: String) {
        viewModelScope.launch {
            gallery.delete(fileName)
            refresh()
        }
    }

    fun setFilter(kind: ScreenshotKind?) {
        _state.value = _state.value.copy(filter = kind)
    }

    fun changeKind(groupId: String, kind: ScreenshotKind) {
        viewModelScope.launch {
            indexRepository.updateKind(groupId, kind)
            refresh()
        }
    }

    /** 全屏查看用的绝对路径；文件名非法或文件已删返回 null。 */
    fun imagePath(fileName: String): String? = gallery.absolutePath(fileName)

    /**
     * 按保留期清理已导入批次的截图（PRD FR-11.8）。
     *
     * 只删「已导入 + 已分类 + 超过保留期」的批次；未导入的截图是待处理材料，永不自动删。
     * 清理失败不影响看图——它是后台杂务，出错就跳过。
     */
    private suspend fun runCleanup() {
        val retention = settingsDataStore.screenshotRetention.first()
        if (retention.isNever) return
        val imported = warEventRepository.importedBatches().keys
        if (imported.isEmpty()) return
        cleanup.run(retention = retention, importedBatchIds = imported)
    }
}