package com.cocwar.next.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.cocwar.next.data.local.entity.MemberEntity

/**
 * 身份候选联表行：`members LEFT JOIN roster_entries`（PRD FR-1.5 / 4.6.3）。
 *
 * 预览页做成员匹配时，候选来源是**全部 Member 的 canonicalName**（离队成员也可能回归），
 * 但「在册 / 职位 / 花名册顺序」只存在于 [com.cocwar.next.data.local.entity.RosterEntryEntity]。
 * 因此这里用 LEFT JOIN 把在册信息带出来，SQL 的 `ORDER BY` 同时保证
 * 「在册优先 → sortOrder 升序 → id 升序」，调用方不再二次猜测排序。
 *
 * 离队（无在册记录）时 [rosterSortOrder] / [rosterRole] 为 null——这不是缺失数据，
 * 而是「没有在册状态」的准确表达（PRD 4.2.5）。
 */
data class MemberIdentityRow(
    @Embedded
    val member: MemberEntity,
    @ColumnInfo(name = "roster_sort_order")
    val rosterSortOrder: Int?,
    /** wire value：`leader` / `coLeader` / `elder` / `member`；离队为 null。 */
    @ColumnInfo(name = "roster_role")
    val rosterRole: String?,
)
