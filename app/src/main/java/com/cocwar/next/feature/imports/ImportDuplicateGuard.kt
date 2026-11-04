package com.cocwar.next.feature.imports

import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.rule.imports.DuplicateImportDetector
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 导入保存前的重复检测（PRD FR-1.7）。
 *
 * 从 [ImportViewModel] 拆出的单一职责协作者：持有「已确认场次 / 查重进行中」两个瞬时状态，
 * 只通过回调读写预览态与继续保存，不直接依赖 Compose、不写库。
 *
 * 行为：
 * - 未确认过：先异步查「同类型 + 同东八区日 + 成员名重合 ≥80%」；
 * - 有候选：发布 `duplicateWarning`，等待用户确认；
 * - 无候选 / 查重失败：直接继续原保存链路（查重失败不阻塞导入）；
 * - 用户确认：记录候选 eventId，本场不再提示；
 * - 用户取消：清掉警告，留在预览。
 */
internal class ImportDuplicateGuard(
    private val warEventRepository: WarEventRepository,
    private val scope: CoroutineScope,
    private val preview: () -> ImportUiState.Preview?,
    private val publish: (ImportUiState.Preview) -> Unit,
    private val proceed: (ImportUiState.Preview) -> Unit,
) {

    private var confirmedEventId: String? = null
    private var running: Boolean = false

    /** 解析/切类型/返回输入态时清空，避免把上一份草稿的确认带到新草稿。 */
    fun reset() {
        confirmedEventId = null
        running = false
    }

    fun requestSave(current: ImportUiState.Preview) {
        if (current.data.duplicateWarning != null) return
        if (confirmedEventId != null) {
            proceed(current)
            return
        }
        checkDuplicate(current)
    }

    private fun checkDuplicate(current: ImportUiState.Preview) {
        if (running) return
        running = true
        scope.launch {
            val candidate = runCatching {
                val signatures = warEventRepository.findEventSignaturesOnDay(
                    type = current.type,
                    epochMillis = current.data.draft.createdAt,
                )
                DuplicateImportDetector.detect(
                    type = current.type,
                    createdAt = current.data.draft.createdAt,
                    memberRawNames = current.data.rows.map { it.rawName },
                    existing = signatures,
                )
            }.getOrNull()
            running = false
            val latest = preview() ?: return@launch
            if (candidate == null) {
                proceed(latest)
                return@launch
            }
            publish(
                latest.copy(
                    data = latest.data.copy(
                        duplicateWarning = DuplicateWarningUi(
                            eventId = candidate.eventId,
                            eventName = WarNameFormatter.displayName(candidate.eventName),
                            overlapPercent = (candidate.overlap * 100).roundToInt(),
                        ),
                    ),
                ),
            )
        }
    }

    /** 用户选择「仍然新建」：记录已确认场次并继续保存（含后续模糊确认）。 */
    fun confirm() {
        val current = preview() ?: return
        val warning = current.data.duplicateWarning ?: return
        confirmedEventId = warning.eventId
        val cleared = current.copy(data = current.data.copy(duplicateWarning = null))
        publish(cleared)
        proceed(cleared)
    }

    /** 用户选择「取消」：清警告，不写库。 */
    fun cancel() {
        val current = preview() ?: return
        publish(current.copy(data = current.data.copy(duplicateWarning = null)))
    }
}
