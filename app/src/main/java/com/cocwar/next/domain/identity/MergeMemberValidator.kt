package com.cocwar.next.domain.identity

import com.cocwar.next.domain.model.Member

/**
 * 全局合并校验（PRD FR-6.7）。
 *
 * 合并 `A → B` 的含义是「同一个真实成员被记成了两个身份」的修正：
 * A 的参战记录改挂到 B、在册归属按用户选择处理、删除 A 的 Member。
 * 合并前的三道闸门（FR-6.7 / 回归锁同场冲突）：
 * 1. A 与 B 必须是两个存在的不同身份（先查 source 再查 target）；
 * 2. **A 与 B 不能在同一场战报里同时出现**（同一个成员不可能一场出现两次）；
 * 3. 两者都在册时必须由用户显式选择保留哪条在册记录。
 *
 * 本对象只做纯校验；实现方（`IdentityCommandRepository.mergeMembers`）在写事务内仍需复核。
 */
object MergeMemberValidator {

    /**
     * 校验合并请求。
     *
     * 判定顺序：
     * - [source] 为空 ⇒ [MergeValidation.SourceNotFound]；
     * - [target] 为空 ⇒ [MergeValidation.TargetNotFound]；
     * - 同 id ⇒ [MergeValidation.SameMember]；
     * - [impact] 缺失或与入参身份 id 不一致（防串对象）⇒ 对应 Source/TargetNotFound；
     * - 有同场冲突 ⇒ [MergeValidation.CoOccurred]（列出全部冲突场次名）；
     * - 两者都在册且 [keepRosterOf] 为空 ⇒ [MergeValidation.RosterChoiceRequired]；
     * - 否则 ⇒ [MergeValidation.Ready]：
     *   - 两者都在册：采用用户选择；
     *   - 只有 source 在册：固定 [KeepRoster.SOURCE]；
     *   - 只有 target 在册：固定 [KeepRoster.TARGET]；
     *   - 都不在册：`null`（忽略传入的选择，避免无效状态）。
     */
    fun validate(
        source: Member?,
        target: Member?,
        impact: MergeImpact?,
        keepRosterOf: KeepRoster?,
    ): MergeValidation {
        if (source == null) return MergeValidation.SourceNotFound
        if (target == null) return MergeValidation.TargetNotFound
        if (source.id == target.id) return MergeValidation.SameMember

        // 防串对象：影响面必须与入参身份 id 一致，否则按缺失处理。
        if (impact == null || impact.source.id != source.id) return MergeValidation.SourceNotFound
        if (impact.target.id != target.id) return MergeValidation.TargetNotFound

        if (impact.coOccurringEventNames.isNotEmpty()) {
            return MergeValidation.CoOccurred(impact.coOccurringEventNames)
        }

        if (impact.sourceInRoster && impact.targetInRoster) {
            return if (keepRosterOf == null) {
                MergeValidation.RosterChoiceRequired
            } else {
                MergeValidation.Ready(impact = impact, keepRosterOf = keepRosterOf)
            }
        }

        val actualChoice = when {
            impact.sourceInRoster -> KeepRoster.SOURCE
            impact.targetInRoster -> KeepRoster.TARGET
            else -> null
        }
        return MergeValidation.Ready(impact = impact, keepRosterOf = actualChoice)
    }
}
