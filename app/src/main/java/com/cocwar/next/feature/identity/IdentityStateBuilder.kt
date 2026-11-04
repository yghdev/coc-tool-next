package com.cocwar.next.feature.identity

import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.MergeSuggestion
import com.cocwar.next.domain.identity.PendingIdentityRecord
import com.cocwar.next.domain.identity.RenameMemberValidator
import com.cocwar.next.domain.identity.RenameValidation
import com.cocwar.next.domain.model.Member

/**
 * 身份页的纯状态组装与校验辅助（无协程/无仓库依赖，便于推理与复用）。
 *
 * ViewModel 只负责数据编排与写操作；把「页面数据 → UI 状态」和「改名预校验」
 * 这类纯逻辑放在这里，避免 ViewModel 膨胀。
 */
internal data class IdentityControls(
    val tab: IdentityTab = IdentityTab.PENDING,
    val selectedPendingIds: Set<Long> = emptySet(),
    val memberSearch: String = "",
    val dialog: IdentityDialog? = null,
    val busy: Boolean = false,
)

/** 只读数据包：全部来自 Repository 的 Flow/一次性读取。 */
internal data class IdentityPageData(
    val pending: List<PendingIdentityRecord>,
    val operations: List<IdentityOperation>,
    val members: List<Member>,
    val rosterMemberIds: Set<Long>,
    val suggestions: List<MergeSuggestion>,
)

/** 页面数据加载结果：Loading/Ready/Error 三态，Error 可被 retry 重新订阅。 */
internal sealed interface IdentityPageResult {

    data object Loading : IdentityPageResult

    data class Ready(val data: IdentityPageData) : IdentityPageResult

    data class Error(val message: String?) : IdentityPageResult
}

/** 组装展示状态：成员列表按搜索词过滤，其余数据原样透传。 */
internal fun buildIdentityContent(
    data: IdentityPageData,
    controls: IdentityControls,
): IdentityUiState.Content {
    val query = controls.memberSearch.trim()
    val visibleMembers = if (query.isEmpty()) {
        data.members
    } else {
        data.members.filter { it.canonicalName.contains(query, ignoreCase = true) }
    }
    return IdentityUiState.Content(
        tab = controls.tab,
        pending = data.pending,
        selectedPendingIds = controls.selectedPendingIds,
        suggestions = data.suggestions,
        operations = data.operations,
        members = visibleMembers,
        allMembers = data.members,
        rosterMemberIds = data.rosterMemberIds,
        memberSearch = controls.memberSearch,
        dialog = controls.dialog,
        busy = controls.busy,
    )
}

/**
 * 改名预校验：占用名集合来自全部 Member（大小写敏感，与数据库唯一索引一致）。
 *
 * @param occupiedNames 调用方负责排除本人当前名字之外的名字；本人旧名由校验器的
 *   「未变化」分支处理。
 */
internal fun validateRenameRequest(
    impact: com.cocwar.next.domain.identity.MemberOperationImpact?,
    newName: String,
    occupiedNames: Set<String>,
): RenameValidation? {
    if (impact == null) return null
    return RenameMemberValidator.validate(impact, newName, occupiedNames)
}
