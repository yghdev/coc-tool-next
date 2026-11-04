package com.cocwar.next.feature.roster

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.MemberDetailData
import com.cocwar.next.domain.roster.RosterAddOutcome
import com.cocwar.next.domain.roster.RosterBatchParseResult
import com.cocwar.next.domain.roster.RosterReplaceOutcome
import com.cocwar.next.domain.roster.RosterReplaceResult

/** 花名册页面状态（PRD FR-6.1 ~ FR-6.5 / 6.8 / 6.9）。 */
sealed interface RosterUiState {

    data object Loading : RosterUiState

    data object Failed : RosterUiState

    data class Content(
        /** 全量在册成员，按「职位等级 → sortOrder → memberId」排好序。 */
        val roster: List<RosterMember>,
        /** 当前筛选（canonicalName 不区分大小写子串）后的可见列表。 */
        val visible: List<RosterMember>,
        val filterQuery: String = "",
        val addDialog: RosterAddDialogState? = null,
        val rolePicker: RosterRolePickerState? = null,
        val removeConfirm: RosterRemoveConfirmState? = null,
        val memberDetail: RosterMemberDetailState? = null,
        val batchUpdate: RosterBatchUpdateState? = null,
        val snackbar: RosterSnackbar? = null,
    ) : RosterUiState
}

/** 手动加人弹层状态（FR-6.2）：[outcome] 由 `RosterAddPlanner.plan` 计算，UI 只渲染。 */
data class RosterAddDialogState(
    val rawText: String = "",
    val outcome: RosterAddOutcome = RosterAddOutcome.Empty(),
    val isSaving: Boolean = false,
    val error: RosterAddError? = null,
)

enum class RosterAddError {
    /** 写库时二次校验发现超过 50 人。 */
    LIMIT_EXCEEDED,

    /** 其他写库失败。 */
    SAVE_FAILED,
}

/** 改职位弹层（FR-6.3）：点职位标签即打开，选择后立即生效、无确认。 */
data class RosterRolePickerState(
    val memberId: Long,
    val memberName: String,
    val currentRole: Role,
    val isSaving: Boolean = false,
)

/** 移出确认（FR-6.4）：必须写明「花名册移除、历史保留」。 */
data class RosterRemoveConfirmState(
    val memberId: Long,
    val memberName: String,
    val role: Role,
)

/** 成员详情弹层状态（FR-6.5）。 */
sealed interface RosterMemberDetailState {

    val memberName: String

    data class Loading(override val memberName: String) : RosterMemberDetailState

    data class Failed(override val memberName: String) : RosterMemberDetailState

    data class Ready(
        override val memberName: String,
        val detail: MemberDetailData,
        val joinedAt: RosterJoinedAtDisplay,
    ) : RosterMemberDetailState
}

/**
 * 入册时间的展示口径（FR-6.5）：
 * - [Recorded]：`RosterEntry.joinedAt` 真实记录；
 * - [DerivedFromFirstWar]：只有首次参战时间，必须明确标注是推导值；
 * - [None]：两者都没有。
 */
sealed interface RosterJoinedAtDisplay {
    data class Recorded(val epochMillis: Long) : RosterJoinedAtDisplay

    data class DerivedFromFirstWar(val epochMillis: Long) : RosterJoinedAtDisplay

    data object None : RosterJoinedAtDisplay
}

/** 一次性 Snackbar 提示（移出撤销 / 失败）。 */
sealed interface RosterSnackbar {
    /** 加人成功。 */
    data class Added(val addedCount: Int) : RosterSnackbar

    /** 移出成功，5 秒内可撤销。 */
    data class Removed(val memberName: String) : RosterSnackbar

    /** 撤销成功。 */
    data class Restored(val memberName: String) : RosterSnackbar

    /** 撤销成功但原 sortOrder 被占用，已插入最近可用位置。 */
    data object RestoreOrderAdjusted : RosterSnackbar

    /** 其它操作失败。 */
    data object ActionFailed : RosterSnackbar
}

/**
 * 批量更新弹层状态（FR-6.8 / 6.9）。
 *
 * 流程：输入文本 → [previewBatch] 生成 [parsed] + [outcome] 四类差异 → [applyBatch] 应用。
 * 空名单 / 超 50 / 解析 error 由 domain 计划拦截，UI 只负责禁用确认并展示原因。
 */
data class RosterBatchUpdateState(
    val rawText: String = "",
    val parsed: RosterBatchParseResult? = null,
    val outcome: RosterReplaceOutcome? = null,
    /** 花名册版识别提示词（复用 `ImportPromptBuilder.rosterPrompt`，注入真实在册名单）。 */
    val identityPrompt: String = "",
    val isApplying: Boolean = false,
    /** 应用失败原因；null 表示尚未失败。备份失败时本地数据未做任何改动。 */
    val failure: RosterBatchApplyError? = null,
    val result: RosterReplaceResult? = null,
)

/** 批量更新应用失败原因（PRD FR-8.3 / 8.8）。 */
enum class RosterBatchApplyError {
    /** 危险操作前自动备份失败：必须中止，不写库。 */
    AUTO_BACKUP_FAILED,

    /** 写库失败：事务整体回滚。 */
    WRITE_FAILED,
}

/** 页面内的纯数据目录（供 ViewModel 计算计划时使用，不直接暴露给 UI）。 */
internal data class RosterCatalog(
    val sortedRoster: List<RosterMember>,
    val members: List<Member>,
)

/** 一次性弹层/提示状态容器：与库内列表分开，避免列表刷新时把弹层吹掉。 */
internal data class RosterTransient(
    val addDialog: RosterAddDialogState? = null,
    val rolePicker: RosterRolePickerState? = null,
    val removeConfirm: RosterRemoveConfirmState? = null,
    val memberDetail: RosterMemberDetailState? = null,
    val batchUpdate: RosterBatchUpdateState? = null,
    val snackbar: RosterSnackbar? = null,
)

/** 花名册反馈时长 Token（PRD FR-6.4：撤销窗口 5 秒）。 */
internal object RosterTiming {
    /** 撤销窗口 5 秒；超时丢弃移除快照。 */
    const val UNDO_WINDOW_MILLIS: Long = 5_000L

    /** 普通提示（加人成功/失败/恢复）可见时长。 */
    const val MESSAGE_WINDOW_MILLIS: Long = 4_000L

    /** 短暂退后台/旋转屏幕时不重订阅列表。 */
    const val STOP_TIMEOUT_MILLIS: Long = 5_000L
}
