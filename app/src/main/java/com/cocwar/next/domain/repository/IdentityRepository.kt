package com.cocwar.next.domain.repository

import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.MemberEventHistory
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.PendingIdentityRecord
import kotlinx.coroutines.flow.Flow

/**
 * 成员身份管理只读查询（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 影响面/冲突在 UI 展示前先读出来，由纯校验器判定；命令仓储在写事务内再校验一次。
 */
interface IdentityRepository {

    /** 全部待确认参战记录（按场次 createdAt 倒序、rank 升序）。 */
    fun observePendingIdentities(): Flow<List<PendingIdentityRecord>>

    /** 改名/合并/批量纠正历史（按 createdAt 倒序）。 */
    fun observeOperations(): Flow<List<IdentityOperation>>

    /** 改名影响面；member 不存在返回 null。 */
    suspend fun getRenameImpact(memberId: Long): MemberOperationImpact?

    /** 合并影响面（含同场冲突场次名）；任一身份不存在返回 null。 */
    suspend fun getMergeImpact(sourceMemberId: Long, targetMemberId: Long): MergeImpact?

    /** 合并建议输入：全部身份 + 各自出现过的战报 id 集合。 */
    suspend fun getMemberEventHistories(): List<MemberEventHistory>
}
