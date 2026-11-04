package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.RosterMember

/**
 * 花名册排序与筛选（PRD FR-6.1）。
 *
 * - 排序：职位等级（首领 → 副首领 → 长老 → 成员）→ 同级按 `sortOrder` 升序；
 *   职位等级直接复用 [com.cocwar.next.domain.model.Role.order]，不在这里重复写等级表；
 * - 筛选：按 `canonicalName` **不区分大小写**的子串匹配；空白 query 返回全部。
 *
 * 这两个函数都是纯函数：不修改入参、不依赖 Android/DB。
 */
object RosterOrdering {

    /**
     * 按 PRD FR-6.1 排序：职位等级 → `sortOrder` 升序 → `memberId` 稳定。
     *
     * `memberId` 只用于完全并列时的确定性（不改变业务顺序）。
     */
    fun sorted(roster: List<RosterMember>): List<RosterMember> =
        roster.sortedWith(
            compareBy<RosterMember> { it.entry.role.order }
                .thenBy { it.entry.sortOrder }
                .thenBy { it.member.id },
        )

    /**
     * 按名字子串筛选（FR-6.1 顶部筛选框）。
     *
     * 返回结果保持 [sorted] 的展示顺序（先排序后筛选），空白 [query] 返回全部。
     * 大小写不敏感（`ABC` 能匹配 `abc` / `Abc`）。
     */
    fun visible(roster: List<RosterMember>, query: String): List<RosterMember> {
        val keyword = query.trim()
        val ordered = sorted(roster)
        if (keyword.isEmpty()) return ordered
        return ordered.filter { it.member.canonicalName.contains(keyword, ignoreCase = true) }
    }
}
