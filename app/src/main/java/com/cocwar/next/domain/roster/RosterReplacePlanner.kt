package com.cocwar.next.domain.roster

import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.imports.identity.ImportIdentityMatcher
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterMember

/**
 * 批量更新（硬替换在册）的差异规划（PRD FR-6.8）。
 *
 * 输入是 [RosterBatchParseResult] 与当前成员 / 在册数据，输出**四类互斥**的预览计划：
 * 新增（`toAdd`）、职位变更（`roleChanges`）、移出（`toRemove`）、无变化（`unchanged`）。
 * UI 只渲染计划与收集确认；真正的多表写入由 `RosterCommandRepository.replaceRoster` 在一个事务里完成。
 *
 * 规则（FR-6.8）：
 * - `parsed.errors` 非空 ⇒ 禁止确认（[RosterReplaceOutcome.Invalid]）；
 * - 空名单 ⇒ 禁止执行，防误清空（[RosterReplaceOutcome.Empty]），无论当前花名册是否为空；
 * - 新名单人数 > 上限（默认 50）⇒ [RosterReplaceOutcome.TooMany]；
 * - 同名候选按在册顺序排列，解析行的 `occurrence` 决定绑定第几个；无法命中则加入 `newMemberNames` 等待新建；
 * - **不删除 Member、不改历史战报**：移出只表现为 RosterEntry 删除（由 Repository 执行）。
 */
object RosterReplacePlanner {

    const val DEFAULT_LIMIT: Int = 50

    fun plan(
        parsed: RosterBatchParseResult,
        members: List<Member>,
        roster: List<RosterMember>,
        limit: Int = DEFAULT_LIMIT,
        returnOverrides: Map<Int, Boolean> = emptyMap(),
    ): RosterReplaceOutcome {
        require(limit >= 0) { "花名册上限不能为负：$limit" }

        // 解析有 error 时一律禁止确认（即使还有有效行，数据也可能是残缺的）。
        if (parsed.errors.isNotEmpty()) return RosterReplaceOutcome.Invalid(parsed.errors)
        // 空名单不执行：防误清空（PRD FR-6.8）。
        if (parsed.entries.isEmpty()) return RosterReplaceOutcome.Empty
        if (parsed.entries.size > limit) {
            return RosterReplaceOutcome.TooMany(limit = limit, total = parsed.entries.size)
        }

        val rosterById = roster.associateBy { it.member.id }
        val candidateProfiles = (members + roster.map { it.member }).distinctBy { it.id }.map { member ->
            val rosterEntry = rosterById[member.id]
            MemberCandidateProfile(
                memberId = member.id,
                canonicalName = member.canonicalName,
                inRoster = rosterEntry != null,
                sortOrder = rosterEntry?.entry?.sortOrder,
                role = rosterEntry?.entry?.role,
            )
        }
        val matches = ImportIdentityMatcher.match(parsed.entries.map { it.name }, candidateProfiles)

        val toAdd = mutableListOf<RosterBatchEntry>()
        val newMemberNames = mutableListOf<String>()
        val roleChanges = mutableListOf<RosterRoleChange>()
        val unchanged = mutableListOf<RosterMember>()
        val keptMemberIds = HashSet<Long>()

        parsed.entries.forEachIndexed { index, entry ->
            val match = matches[index]
            val best = match.bestSuggestion
            val active = best?.let { rosterById[it.memberId] }
            val exactMatch = match.gate == IdentityMatchGate.EXACT_UNIQUE ||
                match.gate == IdentityMatchGate.EXACT_AMBIGUOUS
            if (active != null && exactMatch) {
                if (active.entry.role == entry.role) {
                    unchanged += active
                } else {
                    roleChanges += RosterRoleChange(
                        member = active.member,
                        from = active.entry.role,
                        to = entry.role,
                        sourceIndex = entry.sourceIndex,
                    )
                }
                keptMemberIds += active.member.id
            } else {
                val left = best?.takeIf { !it.inRoster }
                val bindReturn = returnOverrides[entry.sourceIndex] ?: true
                val chosenId = if (bindReturn) left?.memberId else null
                toAdd += entry.copy(
                    existingMemberId = chosenId,
                    returnCandidateId = left?.memberId,
                    returnCandidateName = left?.canonicalName,
                    identitySuggestions = match.suggestions,
                )
                if (chosenId == null) newMemberNames += entry.name
            }
        }

        // 移出 = 在当前在册、但新名单里没有对应身份的人（Member 本身保留）。
        val toRemove = roster.filter { it.member.id !in keptMemberIds }

        return RosterReplaceOutcome.Ready(
            RosterReplacePlan(
                toAdd = toAdd,
                roleChanges = roleChanges,
                toRemove = toRemove,
                unchanged = unchanged,
                newMemberNames = newMemberNames,
                candidateProfiles = candidateProfiles,
                warnings = parsed.warnings,
            ),
        )
    }
}