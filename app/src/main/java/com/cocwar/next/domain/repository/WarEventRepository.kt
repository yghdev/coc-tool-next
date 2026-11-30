package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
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
     * 阶段3A：已导入的截图批次（批次 id → 该战报的「第 N 场」），只读。
     *
     * 场次号口径 = 同一东八区自然月 + 同一类型内的自然序号（`createdAt` 升序、同一时刻按主键升序，
     * 1-based）。`WarEvent` 没有独立的场次号字段（`round` 只对联赛有效、部落战恒 0，
     * 自定义名也没有 SAABBCC 的 CC 可读），因此不另造规则，直接与列表页「第 N 场」一致。
     *
     * 默认空实现：历史 fake / 只读用例不必改动。
     */
    suspend fun importedBatches(): Map<String, Int> = emptyMap()

    /**
     * 导入查重（PRD FR-1.7）：返回与给定时间同一东八区自然日、同类型的已有战报签名。
     *
     * 数据层只返回最小签名（事件信息 + 成员原始名集合），查重阈值属于 domain 纯规则。
     */
    suspend fun findEventSignaturesOnDay(
        type: WarType,
        epochMillis: Long,
    ): List<EventSignature> = emptyList()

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

    // ---------------------------------------------------------------------
    // 阶段二（M1）列表 / 详情 / 编辑所需能力
    // ---------------------------------------------------------------------

    /** 指定类型 + 东八区自然月的战报，按 createdAt 倒序（PRD FR-2.1 / 6.10）。 */
    fun observeEventsByTypeAndMonth(type: WarType, year: Int, month: Int): Flow<List<WarEvent>>

    /**
     * 列表页成员数批量读（PRD FR-2.1）：一次聚合查询返回「场次 id → 成员数」。
     *
     * 列表只需要人数，不应该为此逐场读整场详情（那是 N+1，且每次都是三表事务读）。
     * 默认空实现：只读 fake 与历史用例不必改动，缺失时界面显示「—」。
     */
    suspend fun getMemberCounts(eventIds: List<String>): Map<String, Int> = emptyMap()

    /**
     * 统计/赛季页使用的聚合读模型：指定类型 + 东八区自然月的战报详情
     * （事件 + 参战记录 rank 升序 + 进攻 order 升序），按 createdAt 升序。
     *
     * 数据层应在一次查询链中组装（不要由 UI 逐场 N+1 拉详情），供 MonthlyStats/SeasonStats 纯计算。
     */
    fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>>

    /** 一次性读取单场完整业务快照（删除前做撤销快照 / 详情兜底用）。 */
    suspend fun getEventDetail(eventId: String): WarEventDetail?

    /**
     * 改战报名（PRD FR-3.1）：
     * 非空；若新名是标准 SAABBCC，同步重算 type / round；自定义名允许（type/round 不变）。
     */
    suspend fun renameEvent(eventId: String, newName: String)

    /** 改业务日期（PRD FR-3.1）；归档月份随之变化。 */
    suspend fun updateEventDate(eventId: String, createdAt: Long)

    /**
     * 编辑一次进攻（PRD FR-3.4）：只改 destruction / opponentRank，**不反推星数**；
     * 保存后按 6.9 重算该场汇总。
     */
    suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?)

    /**
     * 本场改名（PRD FR-3.3）：同时改 playerName 与 rawName；
     * 新名字在本场已存在 → 抛 [WarMemberNameConflictException]，不改任何数据。
     */
    suspend fun renameWarMember(warMemberId: Long, newPlayerName: String)

    /**
     * 身份纠正（PRD FR-1.10）：只改 WarMember.memberId 并把 linkStatus 置为 confirmed，
     * rawName / playerName / rank / 进攻数据一律不动；目标身份已在本场 → [MemberAlreadyInEventException]。
     */
    suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    )

    /**
     * 撤销删除时按业务字段还原（PRD FR-2.3）：
     * 事件 id / externalKey 保留，参战与进攻重新插入（内部自增 id 不保证相同），
     * 汇总按 6.9 重算。整体一个事务。
     */
    suspend fun restoreEvent(detail: WarEventDetail)
}
