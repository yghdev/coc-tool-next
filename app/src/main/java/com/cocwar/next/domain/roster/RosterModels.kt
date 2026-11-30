package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.imports.MemberSuggestion

/**
 * 花名册领域模型（PRD FR-6.1–6.5 / 6.8 / 6.9）。
 *
 * 所有「解析 / 规划 / 校验」都是纯函数结果，UI 只负责渲染与收集用户选择；
 * 真正的多表写入由 `RosterCommandRepository` 在一个事务里执行。
 */

/** 手动加人的一个目标；[existingMemberId] 非空表示复用已有 Member（不新建身份）。 */
data class RosterAddTarget(
    val name: String,
    val existingMemberId: Long? = null,
) {
    init {
        require(name.isNotBlank()) { "加人名字不能为空" }
        require(existingMemberId == null || existingMemberId > 0L)
    }
}

/** 手动加人计划：[targets] 全部是净增在册人数；[alreadyInRoster] 是已在册、不重复添加的名字。 */
data class RosterAddPlan(
    val targets: List<RosterAddTarget>,
    val alreadyInRoster: List<String> = emptyList(),
) {
    val netNewCount: Int get() = targets.size
}

sealed interface RosterAddOutcome {
    data class Ready(val plan: RosterAddPlan) : RosterAddOutcome

    /** 没有可添加的名字（空输入 / 全在册）。 */
    data class Empty(val alreadyInRoster: List<String> = emptyList()) : RosterAddOutcome

    data class LimitExceeded(
        val limit: Int,
        val currentCount: Int,
        val netNewCount: Int,
    ) : RosterAddOutcome
}

/** 批量更新解析出的一行。 */
data class RosterBatchEntry(
    val name: String,
    val role: Role = Role.MEMBER,
    /** 同名组内第 k 个（0-based）；解析时按文本顺序生成。 */
    val occurrence: Int = 0,
    /** 源文本行序（用户改绑/回归确认的稳定键）。 */
    val sourceIndex: Int = -1,
    /** 已确定的旧身份（回归/用户改绑）；null 表示新建。 */
    val existingMemberId: Long? = null,
    /** 规划器发现的旧成员候选；非空时 UI 可切换“绑定旧成员/作为新成员”。 */
    val returnCandidateId: Long? = null,
    /** 旧成员候选的显示名，预览页展示“疑似回归：xxx”。 */
    val returnCandidateName: String? = null,
    /** 模糊匹配建议；预览编辑时可采纳为已有身份。 */
    val identitySuggestions: List<MemberSuggestion> = emptyList(),
) {
    init {
        require(name.isNotBlank())
        require(occurrence >= 0)
        require(existingMemberId == null || existingMemberId > 0L)
    }
}

/** FR-6.9 解析结果：不抛异常，warnings/errors 作为正常输出。 */
data class RosterBatchParseResult(
    val entries: List<RosterBatchEntry>,
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

/** 职位变更（批量更新预览用）。 */
data class RosterRoleChange(
    val member: Member,
    val from: Role,
    val to: Role,
    /** 对应批次文本的行号；旧调用方没有时保持 -1。 */
    val sourceIndex: Int = -1,
)

/**
 * 批量更新（硬替换在册）的差异计划（FR-6.8）。
 *
 * 四类互斥：新增 / 职位变更 / 移出 / 无变化；[newMemberNames] 标记需要新建 Member 的名字。
 */
data class RosterReplacePlan(
    val toAdd: List<RosterBatchEntry>,
    val roleChanges: List<RosterRoleChange>,
    val toRemove: List<RosterMember>,
    val unchanged: List<RosterMember>,
    val newMemberNames: List<String> = emptyList(),
    /** 身份编辑可选的全部成员。 */
    val candidateProfiles: List<MemberCandidateProfile> = emptyList(),
    val warnings: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
) {
    val totalAfter: Int get() = toAdd.size + roleChanges.size + unchanged.size
}

sealed interface RosterReplaceOutcome {
    data class Ready(val plan: RosterReplacePlan) : RosterReplaceOutcome

    /** 计划后人数超过 50，禁止确认。 */
    data class TooMany(val limit: Int, val total: Int) : RosterReplaceOutcome

    /** 空名单不执行（防误清空），无论当前花名册是否为空。 */
    data object Empty : RosterReplaceOutcome

    /** 解析存在 error，禁止确认。 */
    data class Invalid(val errors: List<String>) : RosterReplaceOutcome
}

/** 移出花名册时的完整快照，撤销必须原样还原（FR-6.4）。 */
data class RosterRemovedSnapshot(
    val memberId: Long,
    val memberName: String,
    val role: Role,
    val joinedAt: Long?,
    val sortOrder: Int,
) {
    init {
        require(memberId > 0L)
        require(memberName.isNotBlank())
        require(sortOrder >= 0)
        require(joinedAt == null || joinedAt > 0L)
    }
}

/** 撤销移出结果；[sortOrderAdjusted] = 原排序已被占用，插到最近可用位置（FR-6.4）。 */
data class RosterRestoreResult(
    val entry: com.cocwar.next.domain.model.RosterEntry,
    val sortOrderAdjusted: Boolean,
)

/** 手动加人落库结果。 */
data class RosterAddResult(
    val addedCount: Int,
    val createdMemberCount: Int,
)

/** 批量更新落库结果。 */
data class RosterReplaceResult(
    val addedCount: Int,
    val removedCount: Int,
    val roleChangedCount: Int,
    val createdMemberCount: Int,
)