package com.cocwar.next.feature.identity

import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.MergeSuggestion
import com.cocwar.next.domain.identity.MergeValidation
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.PendingIdentityRecord
import com.cocwar.next.domain.identity.RenameValidation
import com.cocwar.next.domain.model.Member

/** 成员身份页四个 tab（PRD FR-6.10）。 */
enum class IdentityTab {
    PENDING,
    SUGGESTIONS,
    OPERATIONS,
    MEMBERS,
}

/**
 * 成员身份页状态（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 只依赖 domain 输出模型；影响面与校验结果由 domain 纯校验器给出，UI 不自己算口径。
 */
sealed interface IdentityUiState {

    data object Loading : IdentityUiState

    data class Failed(val message: String?) : IdentityUiState

    data class Content(
        val tab: IdentityTab,
        val pending: List<PendingIdentityRecord>,
        val selectedPendingIds: Set<Long>,
        val suggestions: List<MergeSuggestion>,
        val operations: List<IdentityOperation>,
        /** 按搜索词过滤后的成员列表（展示用）。 */
        val members: List<Member>,
        /** 未过滤的全部成员（弹层选择器用）。 */
        val allMembers: List<Member>,
        val rosterMemberIds: Set<Long>,
        val memberSearch: String,
        val dialog: IdentityDialog?,
        val busy: Boolean,
    ) : IdentityUiState
}

/** 当前打开的弹层。 */
sealed interface IdentityDialog {

    /** 批量纠正：先选目标成员。 */
    data class PickPendingTarget(val recordIds: Set<Long>) : IdentityDialog

    /** 从成员行发起合并：先选目标成员（排除源）。 */
    data class PickMergeTarget(val source: Member) : IdentityDialog

    /** 改名弹层；[validation] 为 null 表示影响面仍在加载。 */
    data class Rename(
        val member: Member,
        val newName: String,
        val impact: MemberOperationImpact?,
        val validation: RenameValidation?,
    ) : IdentityDialog

    /** 合并确认弹层；[validation] 为 null 表示影响面仍在加载。 */
    data class Merge(
        val source: Member,
        val target: Member,
        val impact: MergeImpact?,
        val validation: MergeValidation?,
        val keepRosterOf: KeepRoster? = null,
    ) : IdentityDialog
}

/** 改名成功后的撤销快照：把 canonicalName 改回旧名，历史记录本来就没动。 */
data class RenameUndo(
    val memberId: Long,
    val previousName: String,
    val currentName: String,
)

/** ViewModel → 界面的一次性事件。 */
sealed interface IdentityUiEvent {

    data class Message(val message: IdentityMessage) : IdentityUiEvent

    /** 改名成功：Snackbar 带「撤销」动作。 */
    data class RenameSucceeded(
        val message: IdentityMessage,
        val undo: RenameUndo,
    ) : IdentityUiEvent
}

/**
 * 可由界面映射成文案的消息类型。
 *
 * ViewModel 只产出类型与参数、不拼中文文案：文案全部在 `strings_identity.xml`。
 */
sealed interface IdentityMessage {

    data object BackupFailed : IdentityMessage

    data class RenameDone(val newName: String) : IdentityMessage

    data class RenameUndone(val previousName: String) : IdentityMessage

    data class UndoBlocked(val previousName: String) : IdentityMessage

    data class MergeDone(val sourceName: String, val targetName: String) : IdentityMessage

    data class PendingCorrected(val corrected: Int, val skipped: Int) : IdentityMessage

    data class OperationFailed(val detail: String?) : IdentityMessage
}
