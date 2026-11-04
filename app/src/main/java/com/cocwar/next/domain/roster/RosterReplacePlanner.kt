package com.cocwar.next.domain.roster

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
 * - 名字按 `canonicalName` 精确匹配已有 [Member]：唯一命中复用身份，否则加入 `newMemberNames` 等待新建；
 * - **不删除 Member、不改历史战报**：移出只表现为 RosterEntry 删除（由 Repository 执行）。
 */
object RosterReplacePlanner {

    const val DEFAULT_LIMIT: Int = 50

    fun plan(
        parsed: RosterBatchParseResult,
        members: List<Member>,
        roster: List<RosterMember>,
        limit: Int = DEFAULT_LIMIT,
    ): RosterReplaceOutcome {
        require(limit >= 0) { "花名册上限不能为负：$limit" }

        // 解析有 error 时一律禁止确认（即使还有有效行，数据也可能是残缺的）。
        if (parsed.errors.isNotEmpty()) return RosterReplaceOutcome.Invalid(parsed.errors)
        // 空名单不执行：防误清空（PRD FR-6.8）。
        if (parsed.entries.isEmpty()) return RosterReplaceOutcome.Empty
        if (parsed.entries.size > limit) {
            return RosterReplaceOutcome.TooMany(limit = limit, total = parsed.entries.size)
        }

        // 名字 → 已有 Member；同名时在册记录优先（它带当前职位）。
        val memberByName = LinkedHashMap<String, Member>()
        roster.forEach { memberByName.putIfAbsent(it.member.canonicalName, it.member) }
        members.forEach { memberByName.putIfAbsent(it.canonicalName, it) }
        val rosterByMemberId = roster.associateBy { it.member.id }

        val toAdd = mutableListOf<RosterBatchEntry>()
        val newMemberNames = mutableListOf<String>()
        val roleChanges = mutableListOf<RosterRoleChange>()
        val unchanged = mutableListOf<RosterMember>()
        val keptMemberIds = HashSet<Long>()

        parsed.entries.forEach { entry ->
            val existingMember = memberByName[entry.name]
            val existingRosterEntry = existingMember?.let { rosterByMemberId[it.id] }
                ?: roster.firstOrNull { it.member.canonicalName == entry.name }
            when {
                existingRosterEntry == null -> {
                    toAdd += entry
                    if (existingMember == null) newMemberNames += entry.name
                }
                existingRosterEntry.entry.role == entry.role -> unchanged += existingRosterEntry
                else -> roleChanges += RosterRoleChange(
                    member = existingRosterEntry.member,
                    from = existingRosterEntry.entry.role,
                    to = entry.role,
                )
            }
            existingMember?.let { keptMemberIds += it.id }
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
                warnings = parsed.warnings,
            ),
        )
    }
}
