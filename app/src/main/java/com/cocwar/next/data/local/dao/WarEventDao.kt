package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.cocwar.next.data.local.entity.WarEventEntity
import kotlinx.coroutines.flow.Flow

/**
 * 战报聚合的 DAO。
 *
 * 只暴露 Repository 需要的查询：列表（createdAt 倒序）、月份窗口（左闭右开）、
 * 计数、详情用的单条读取、`externalKey` 幂等查重。
 * 列表排序依据 PRD FR-2.1 / 6.5（`createdAt`），月份窗口由 MonthWindow 计算（PRD 6.10）。
 */
@Dao
interface WarEventDao {

    @Query("SELECT * FROM war_events ORDER BY created_at DESC")
    fun observeAll(): Flow<List<WarEventEntity>>

    /**
     * 月份窗口查询：`[startInclusive, endExclusive)` 左闭右开（PRD 6.10）。
     * 边界值由调用方用 MonthWindow 计算，DAO 不做时区换算。
     */
    @Query(
        "SELECT * FROM war_events WHERE created_at >= :startInclusive AND created_at < :endExclusive " +
            "ORDER BY created_at DESC",
    )
    fun observeInRange(startInclusive: Long, endExclusive: Long): Flow<List<WarEventEntity>>

    /**
     * 指定类型 + 月份窗口的战报（PRD FR-2.1：列表按类型互斥筛选）。
     *
     * [type] 用 wire value（`war` / `league`），与落库形态一致；窗口左闭右开（PRD 6.10）。
     */
    @Query(
        "SELECT * FROM war_events WHERE type = :type " +
            "AND created_at >= :startInclusive AND created_at < :endExclusive " +
            "ORDER BY created_at DESC",
    )
    fun observeByTypeAndRange(
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<WarEventEntity>>

    /**
     * 统计 / 联赛赛季用：指定类型 + 月份窗口的事件，按 `createdAt` **升序**（与列表的倒序查询分开）。
     *
     * 同一 `createdAt` 再按主键 `id` 升序，保证多事件顺序稳定、UI 不会因查询计划抖动而乱序。
     * 窗口左闭右开（PRD 6.10），[type] 用 wire value（`war` / `league`）。
     */
    @Query(
        "SELECT * FROM war_events WHERE type = :type " +
            "AND created_at >= :startInclusive AND created_at < :endExclusive " +
            "ORDER BY created_at ASC, id ASC",
    )
    fun observeByTypeAndRangeAscending(
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<WarEventEntity>>

    /** 同 [observeByTypeAndRange] 的计数（PRD FR-1.6：联赛当月场次预检）。 */
    @Query(
        "SELECT COUNT(*) FROM war_events WHERE type = :type " +
            "AND created_at >= :startInclusive AND created_at < :endExclusive",
    )
    suspend fun countByTypeAndRange(type: String, startInclusive: Long, endExclusive: Long): Int

    /**
     * 成员详情页月度轻量读（FR-6.5）：只取该成员参战的场次（JOIN `war_members` 过滤
     * `member_id`），顺序与统计读一致（`createdAt` 升序、同刻按主键升序）。
     */
    @Query(
        "SELECT war_events.* FROM war_events " +
            "INNER JOIN war_members ON war_members.event_id = war_events.id " +
            "WHERE war_members.member_id = :memberId AND war_events.type = :type " +
            "AND war_events.created_at >= :startInclusive AND war_events.created_at < :endExclusive " +
            "ORDER BY war_events.created_at ASC, war_events.id ASC",
    )
    fun observeByMemberAndTypeRangeAscending(
        memberId: Long,
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<WarEventEntity>>

    /** 同 [countByTypeAndRange] 的响应式版本（该类型当月总场次 = 成员参与率分母）。 */
    @Query(
        "SELECT COUNT(*) FROM war_events WHERE type = :type " +
            "AND created_at >= :startInclusive AND created_at < :endExclusive",
    )
    fun observeCountByTypeAndRange(type: String, startInclusive: Long, endExclusive: Long): Flow<Int>

    /**
     * 一次性读取某月窗口内的全部事件（导入按 4.3 取号用：需要当月全部战报名）。
     * 与 [observeInRange] 的区别只是「一次读取」而不是「持续观察」。
     */
    @Query(
        "SELECT * FROM war_events WHERE created_at >= :startInclusive AND created_at < :endExclusive " +
            "ORDER BY created_at ASC",
    )
    suspend fun getInRange(startInclusive: Long, endExclusive: Long): List<WarEventEntity>

    /**
     * 阶段3A：全部战报，`createdAt` 升序（同一时刻再按主键升序，保证顺序稳定）。
     *
     * 供「批次 → 第 N 场」计算用：[source_batch_id] 的场次号是**同类型同月内的自然序号**，
     * 没有批次的场次同样占一个序号，因此不能只查 `source_batch_id IS NOT NULL` 的行。
     */
    @Query("SELECT * FROM war_events ORDER BY created_at ASC, id ASC")
    suspend fun getAllAscending(): List<WarEventEntity>

    @Query("SELECT COUNT(*) FROM war_events")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM war_events WHERE id = :eventId LIMIT 1")
    fun observeById(eventId: String): Flow<WarEventEntity?>

    @Query("SELECT * FROM war_events WHERE id = :eventId LIMIT 1")
    suspend fun getById(eventId: String): WarEventEntity?

    /** 重复导入幂等判断：`externalKey` 即备份里的「事件ID」（PRD 4.2.1 / FR-8.2）。 */
    @Query("SELECT * FROM war_events WHERE external_key = :externalKey LIMIT 1")
    suspend fun getByExternalKey(externalKey: String): WarEventEntity?

    /**
     * 阶段3B：截图批次是否已经落库（一个批次最多一场，由 `source_batch_id` 的 UNIQUE 索引兜底）。
     * 返回整行是因为失败提示要带上「已导入那场的战报名」。
     */
    @Query("SELECT * FROM war_events WHERE source_batch_id = :sourceBatchId LIMIT 1")
    suspend fun getBySourceBatchId(sourceBatchId: String): WarEventEntity?

    /** 返回 rowid；`war_events` 主键是 TEXT，Repository 不使用该返回值。 */
    @Insert
    suspend fun insert(entity: WarEventEntity): Long

    @Update
    suspend fun update(entity: WarEventEntity)

    /** 参战记录与进攻由外键 CASCADE 删除（PRD 4.2.6 / 4.8）。 */
    @Query("DELETE FROM war_events WHERE id = :eventId")
    suspend fun deleteById(eventId: String): Int

    // ---------------------------------------------------------------------
    // 备份（PRD 7.2 / FR-8.1 / FR-8.2）：「文件内行序按主键升序」必须是确定性的。
    // ---------------------------------------------------------------------

    /** 导出：按主键（TEXT id）升序读全部事件，保证同一份数据每次导出行序一致（PRD 7.2）。 */
    @Query("SELECT * FROM war_events ORDER BY id ASC")
    suspend fun getAllOrdered(): List<WarEventEntity>

    /** 本地战报条数（PRD FR-8.3：空库导入不需要自动备份）。 */
    @Query("SELECT COUNT(*) FROM war_events")
    suspend fun countAll(): Int

    /**
     * 导入匹配第 3 步（PRD FR-8.2）：同 `type` + `createdAt` 精确到秒的候选。
     *
     * 时间窗口左闭右开 `[secondStart, secondStart + 1000)`；具体是否同一场由调用方
     * 再比较「两边战报名都是标准 SAABBCC 且相等」决定。
     */
    @Query(
        "SELECT * FROM war_events WHERE type = :type " +
            "AND created_at >= :startInclusive AND created_at < :endExclusive " +
            "ORDER BY created_at ASC",
    )
    suspend fun getByTypeAndCreatedAtRange(
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): List<WarEventEntity>

    /**
     * 「清空后导入」隐藏维护动作（PRD FR-8.2 / FR-8.8）：删除全部战报。
     * 参战记录与进攻由外键 CASCADE 删除；Member / 在册记录保留，由调用方决定是否再清。
     */
    @Query("DELETE FROM war_events")
    suspend fun deleteAll(): Int
}
