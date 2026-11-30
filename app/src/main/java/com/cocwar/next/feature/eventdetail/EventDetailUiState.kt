package com.cocwar.next.feature.eventdetail

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.rule.stats.OpponentRelation
import com.cocwar.next.domain.rule.stats.SingleEventStats

/**
 * 战报详情页状态（FR-3.1 ~ FR-3.5）。
 *
 * 详情 Flow 直接来自 Repository（Room 是唯一权威）；所有派生值（统计、职位覆盖、
 * 空刀名单、待确认数）都在 ViewModel 里由 domain 纯函数算出，Composable 不做业务判断。
 */
sealed interface EventDetailUiState {

    data object Loading : EventDetailUiState

    /** 事件不存在（被删除或路由失效）：中性空态，不显示「加载失败」。 */
    data object NotFound : EventDetailUiState

    /**
     * 读取失败（库损坏 / 迁移后约束不满足）：与 [NotFound] 严格区分。
     *
     * 没有这一支时，Room 读异常会让 Flow 终止、页面永远停在 Loading；
     * 而把失败当成 NotFound 又会告诉用户「这场战报不存在」，都是错的。
     */
    data class Failed(val message: String) : EventDetailUiState

    data class Content(
        val event: WarEvent,
        val stats: SingleEventStats,
        /** 成员行，已按 `rank` 升序（PRD 6.5：就是游戏截图行序）。 */
        val rows: List<EventMemberRow>,
        /** 空刀人员公示，按 `rank` 升序（FR-3.5）。 */
        val emptyAttackers: List<EmptyAttacker>,
        /** 待确认身份条数（FR-1.10 的可见标记）。 */
        val pendingCount: Int,
        /** 身份纠正弹层的全部候选身份（按 canonicalName 排序）。 */
        val allMembers: List<Member>,
        /**
         * 上传行溯源图的批次 id（PRD FR-7.7）；null = 这场没有溯源图
         * （CSV 导入、手工新建、或识别时还没开这个能力）。
         */
        val traceBatchId: String? = null,
    ) : EventDetailUiState
}

/**
 * 成员表一行。
 *
 * [displayRole] 已按 PRD 4.4 解析：在册职位覆盖快照，离队（无在册记录）回退快照。
 */
data class EventMemberRow(
    val warMember: WarMember,
    val displayRole: Role,
    val attacks: List<EventAttackSlot>,
)

/** 一个进攻槽位；[attack] 为 null 表示库里没有该槽位（防御式，正常导入会补 0 占位）。 */
data class EventAttackSlot(
    val order: Int,
    val attack: Attack?,
    /** 仅有实际出刀（`destruction > 0`）时有关系；空刀为 null。 */
    val relation: OpponentRelation?,
) {
    val isPersisted: Boolean get() = attack != null && attack.isPersisted
}

/** 空刀公示行。 */
data class EmptyAttacker(
    val rank: Int,
    val memberName: String,
)

/** 身份纠正前的快照，供 Snackbar「撤销」还原 `memberId` 与 `linkStatus`（FR-1.10）。 */
data class IdentitySnapshot(
    val warMemberId: Long,
    val memberId: Long,
    val linkStatus: LinkStatus,
)

/** ViewModel → 界面的一次性事件（Snackbar / 撤销动作）。 */
sealed interface EventDetailUiEvent {

    data class Error(val kind: EventDetailError) : EventDetailUiEvent

    /** 身份纠正成功；界面展示「已关联到「X」」+ 撤销。 */
    data class IdentityCorrected(
        val targetName: String,
        val snapshot: IdentitySnapshot,
    ) : EventDetailUiEvent

    data object IdentityUndone : EventDetailUiEvent

    /** 战报已删除：界面展示提示并返回列表（PRD FR-2.3 的详情入口）。 */
    data object EventDeleted : EventDetailUiEvent

    /** 删除失败：Snackbar 提示，留在详情页让用户重试。 */
    data object EventDeleteFailed : EventDetailUiEvent
}

/**
 * 可由界面映射成文案的错误类型。
 *
 * ViewModel 只产出类型与参数、不拼文案：文案全部在 `strings_eventdetail.xml`。
 */
sealed interface EventDetailError {

    data object BlankEventName : EventDetailError

    data object BlankMemberName : EventDetailError

    data class MemberNameConflict(val name: String) : EventDetailError

    data class MemberAlreadyInEvent(val name: String) : EventDetailError

    data object InvalidDestruction : EventDetailError

    data object InvalidOpponentRank : EventDetailError

    data object AttackNotPersisted : EventDetailError

    data object InvalidDate : EventDetailError

    /** 尚未通过 [load] 绑定战报就触发导出。 */
    data object ExportNotLoaded : EventDetailError

    /** 导出时战报已不存在（被删除或路由失效）。 */
    data object ExportEventNotFound : EventDetailError

    /** 导出读取/格式化失败；不携带任何 CSV/战报内容，避免日志泄露。 */
    data object ExportFailed : EventDetailError

    /** 其他失败；[detail] 是异常信息（可能为空）。 */
    data class OperationFailed(val detail: String?) : EventDetailError
}
