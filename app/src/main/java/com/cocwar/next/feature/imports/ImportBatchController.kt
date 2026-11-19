package com.cocwar.next.feature.imports

import com.cocwar.next.domain.repository.WarEventRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 截图批次的导入状态（阶段3B）：当前选中的批次 + 「哪些批次已导入过、分别是第几场」。
 *
 * 抽成独立协作者的原因与 [ImportPromptController] 相同：ViewModel 只留状态机，
 * 批次相关的查询与清理集中在一处，也便于在 JVM 单测里单独驱动（不碰 Compose）。
 *
 * 口径：一个批次最多落一场战报（DB 层 UNIQUE 索引兜底），所以这里是「批次 → 第 N 场」的单值映射。
 */
internal class ImportBatchController(
    private val warEventRepository: WarEventRepository,
    private val scope: CoroutineScope,
) {

    private val _selectedBatchId = MutableStateFlow<String?>(null)
    private val _importedBatches = MutableStateFlow<Map<String, Int>>(emptyMap())

    /**
     * 当前选中批次的 id；保存时作为 `ImportCommitRequest.sourceBatchId` 写入。
     * null 表示这份材料不是来自截图批次（CSV 粘贴 / 选择文件 / 备份恢复）。
     */
    val selectedBatchId: StateFlow<String?> = _selectedBatchId.asStateFlow()

    /** 批次 id → 已导入那场的「第 N 场」（选择器禁用与文案用）。 */
    val importedBatches: StateFlow<Map<String, Int>> = _importedBatches.asStateFlow()

    init {
        refresh()
    }

    /** 用户换材料 / 清空材料：只在非空时记录，null 表示回到「没有批次来源」。 */
    fun select(groupId: String?) {
        _selectedBatchId.value = groupId
    }

    /** 导入成功：清空选中批次并刷新清单，选择器立刻变成「已导入 · 第 N 场」。 */
    fun onImportSucceeded() {
        _selectedBatchId.value = null
        refresh()
    }

    /** 重新读取「已导入」清单（进页面、导入成功、图库变化时调用）。 */
    fun refresh() {
        scope.launch {
            _importedBatches.value = warEventRepository.importedBatches()
        }
    }
}
