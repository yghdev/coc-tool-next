package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterAddResult
import com.cocwar.next.domain.roster.RosterRemovedSnapshot
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterReplaceResult
import com.cocwar.next.domain.roster.RosterRestoreResult

/**
 * 花名册写路径（PRD FR-6.2 / 6.3 / 6.4 / 6.8）。
 *
 * 为什么单独一个接口：这些动作都要求「Member + RosterEntry 在一个事务里」，
 * 如果拆给 MemberRepository 与 RosterRepository，调用方就得自己拼事务，破坏低耦合。
 * 读路径继续走 [RosterRepository] / [MemberRepository]。
 */
interface RosterCommandRepository {

    /** 手动加人：按计划复用/新建身份 + 建在册记录，单事务；超 50 抛 [RosterLimitExceededException]。 */
    suspend fun addMembers(plan: RosterAddPlan, now: Long): RosterAddResult

    /** 改职位：只改 `RosterEntry.role`（FR-6.3）。 */
    suspend fun updateRole(memberId: Long, role: Role)

    /** 移出花名册：删除在册记录并返回完整快照供撤销（FR-6.4）。 */
    suspend fun removeMember(memberId: Long): RosterRemovedSnapshot

    /** 撤销移出：优先还原原 sortOrder；被占用时插到最近可用位置并标记（FR-6.4）。 */
    suspend fun restoreMember(snapshot: RosterRemovedSnapshot): RosterRestoreResult

    /**
     * 批量更新（硬替换在册）：按计划新增/改职位/移出，Member 不删除（FR-6.8）。
     * 空名单 / 超 50 在调用前由领域计划拦截；实现仍必须在事务内二次校验上限。
     */
    suspend fun replaceRoster(plan: RosterReplacePlan, now: Long): RosterReplaceResult
}

/** 花名册超过 50 人（PRD 4.2.6 / FR-6.2 / 6.8）；写库前抛出，不产生半份数据。 */
class RosterLimitExceededException(
    val limit: Int,
    val currentCount: Int,
    val requestedCount: Int,
) : IllegalStateException("花名册将达 ${currentCount + requestedCount} 人，超过上限 $limit")
