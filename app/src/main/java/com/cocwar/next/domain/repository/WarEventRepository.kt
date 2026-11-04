package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import kotlinx.coroutines.flow.Flow

/**
 * 战报数据入口（Domain 层接口，实现在 data 层）。
 *
 * 所有多表写入必须在一次事务内完成（PRD 8.2）；本接口的 [saveWarEvent] 即该原子操作。
 */
interface WarEventRepository {

    /** 全部战报，按 createdAt 倒序（PRD FR-2.1）。 */
    fun observeEvents(): Flow<List<WarEvent>>

    /** 指定东八区自然月的战报，按 createdAt 倒序（PRD 6.10 / FR-4.1）。 */
    fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>>

    fun observeEventCount(): Flow<Int>

    /** 单场详情（含成员与进攻），不存在时发射 null。 */
    fun observeEventDetail(eventId: String): Flow<WarEventDetail?>

    suspend fun getByExternalKey(externalKey: String): WarEvent?

    /**
     * 事务保存「战报 + 参战记录 + 进攻」。
     *
     * - 入参成员必须已通过 [MemberRepository] 建立身份（[WarMemberWithAttacks.warMember] 的 memberId 有效）；
     * - 写入前用 `WarAggregateRules.validate` 校验，有 error 级违规时抛
     *   [WarEventValidationException] 且不落任何数据；
     * - 保存成功后按 PRD 6.9 重算 `clanTotalStars` / `clanTotalDestruction`；
     * - `externalKey` 冲突时抛 [DuplicateWarEventException]（幂等判断由调用方负责）。
     */
    suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>)

    /** 删除战报；参战记录与进攻由外键级联删除，Member 与在册记录保留（PRD 4.8）。 */
    suspend fun deleteEvent(eventId: String)
}
