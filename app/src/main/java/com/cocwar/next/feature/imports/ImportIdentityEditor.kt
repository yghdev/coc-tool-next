package com.cocwar.next.feature.imports

import com.cocwar.next.domain.model.LinkStatus

/**
 * 预览页的行级身份编辑（PRD FR-1.5 / FR-1.10）。
 *
 * 全部是「当前预览数据 → 新预览数据」的状态变换，与 Android / 协程无关；
 * 从 [ImportViewModel] 抽出后 ViewModel 只保留状态机与通道接线。
 */
internal class ImportIdentityEditor(
    private val state: () -> ImportUiState,
    private val publish: (ImportUiState) -> Unit,
) {

    /** 采用建议身份（唯一命中 / 相似命中都按「已确认」处理）。 */
    fun selectSuggested(rank: Int) {
        updateRow(rank) { row ->
            val suggestion = row.match.bestSuggestion ?: return@updateRow row
            row.copy(
                identity = RowIdentityChoice.UseExisting(
                    memberId = suggestion.memberId,
                    memberName = suggestion.canonicalName,
                    linkStatus = LinkStatus.CONFIRMED,
                    returnSuspected = !suggestion.inRoster,
                ),
            )
        }
    }

    /** 从在册名单里选一个身份；已被其他行占用则不改（一场一个身份只能出现一次）。 */
    fun selectExistingMember(rank: Int, memberId: Long) {
        updatePreview { data ->
            val candidate = data.candidates.firstOrNull { it.memberId == memberId }
                ?: return@updatePreview data
            val usedByOtherRow = data.rows.any { other ->
                other.rank != rank &&
                    (other.identity as? RowIdentityChoice.UseExisting)?.memberId == memberId
            }
            if (usedByOtherRow) return@updatePreview data
            data.copy(
                rows = data.rows.map { row ->
                    if (row.rank == rank) {
                        row.copy(
                            identity = RowIdentityChoice.UseExisting(
                                memberId = candidate.memberId,
                                memberName = candidate.canonicalName,
                                linkStatus = LinkStatus.CONFIRMED,
                                returnSuspected = !candidate.inRoster,
                            ),
                        )
                    } else {
                        row
                    }
                },
                saveFailure = null,
            )
        }
    }

    /** 作为新成员导入（可改名）；与本场其他「新成员」同名则不改。 */
    fun createNewMember(rank: Int, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        updatePreview { data ->
            val duplicateOfOtherNew = data.rows.any { other ->
                other.rank != rank &&
                    (other.identity as? RowIdentityChoice.CreateNew)?.canonicalName == trimmed
            }
            if (duplicateOfOtherNew) return@updatePreview data
            data.copy(
                rows = data.rows.map { row ->
                    if (row.rank == rank) row.copy(identity = RowIdentityChoice.CreateNew(trimmed)) else row
                },
                saveFailure = null,
            )
        }
    }

    private fun updateRow(rank: Int, transform: (ImportRowUi) -> ImportRowUi) {
        updatePreview { data ->
            data.copy(
                rows = data.rows.map { if (it.rank == rank) transform(it) else it },
                saveFailure = null,
            )
        }
    }

    private fun updatePreview(transform: (ImportPreviewData) -> ImportPreviewData) {
        val current = state() as? ImportUiState.Preview ?: return
        publish(current.copy(data = transform(current.data)))
    }
}
