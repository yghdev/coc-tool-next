package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.cocwar.next.data.local.entity.AttackEntity
import kotlinx.coroutines.flow.Flow

/**
 * 进攻 DAO（PRD 4.2.4）。
 *
 * 详情页要一次性拿到某场全部进攻，所以提供按 `event_id` 的 JOIN 查询；
 * 排序与成员一致：先按 `rank` 升序，再按 `attack_order` 升序。
 */
@Dao
interface AttackDao {

    @Query(
        "SELECT attacks.* FROM attacks " +
            "INNER JOIN war_members ON attacks.war_member_id = war_members.id " +
            "WHERE war_members.event_id = :eventId " +
            "ORDER BY war_members.rank ASC, attacks.attack_order ASC",
    )
    fun observeByEvent(eventId: String): Flow<List<AttackEntity>>

    /**
     * 一次性读取某场全部进攻（详情 / 撤销快照 / 汇总重算用）。
     * 排序与 [observeByEvent] 一致：先 `rank` 升序、再 `attack_order` 升序（PRD 6.5）。
     */
    @Query(
        "SELECT attacks.* FROM attacks " +
            "INNER JOIN war_members ON attacks.war_member_id = war_members.id " +
            "WHERE war_members.event_id = :eventId " +
            "ORDER BY war_members.rank ASC, attacks.attack_order ASC",
    )
    suspend fun getByEvent(eventId: String): List<AttackEntity>

    @Query("SELECT * FROM attacks WHERE war_member_id = :warMemberId ORDER BY attack_order ASC")
    suspend fun getByWarMember(warMemberId: Long): List<AttackEntity>

    @Query("SELECT * FROM attacks WHERE id = :attackId LIMIT 1")
    suspend fun getById(attackId: Long): AttackEntity?

    /**
     * 编辑一次进攻（PRD FR-3.4）：只改 `destruction` / `opponent_rank`。
     *
     * **不反推星数**：`war_members.total_stars` 属于成员行，本语句不触碰它；
     * 保存后由 Repository 按 PRD 6.9 重算事件汇总。
     */
    @Query(
        "UPDATE attacks SET destruction = :destruction, opponent_rank = :opponentRank " +
            "WHERE id = :attackId",
    )
    suspend fun updateDestructionAndOpponentRank(
        attackId: Long,
        destruction: Int,
        opponentRank: Int?,
    ): Int

    @Insert
    suspend fun insert(entity: AttackEntity): Long

    /** 导出：按自增主键升序读全部进攻（确定性，PRD 7.2）。 */
    @Query("SELECT * FROM attacks ORDER BY id ASC")
    suspend fun getAllOrdered(): List<AttackEntity>

    /**
     * 统计 / 联赛赛季聚合读（避免 UI 逐场 N+1）：一次取出指定类型 + 月份窗口内**全部**进攻。
     *
     * JOIN `war_members` → `war_events` 过滤 `type` 与 `created_at`（左闭右开，PRD 6.10）；
     * 行序按 `attack_order` 升序，具体按成员分组由 Repository 完成。
     */
    @Query(
        "SELECT attacks.* FROM attacks " +
            "INNER JOIN war_members ON attacks.war_member_id = war_members.id " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "WHERE war_events.type = :type " +
            "AND war_events.created_at >= :startInclusive AND war_events.created_at < :endExclusive " +
            "ORDER BY attacks.attack_order ASC",
    )
    fun observeByTypeAndRange(
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<AttackEntity>>

    /**
     * 成员详情页月度轻量读（FR-6.5）：该成员在指定类型 + 月窗口内的进攻行。
     * JOIN `war_members`（过滤 `member_id`）→ `war_events`（过滤 `type` 与 `created_at`）；
     * 按成员分组与排序由 Repository 完成（见 `EventDetailAssembler`）。
     */
    @Query(
        "SELECT attacks.* FROM attacks " +
            "INNER JOIN war_members ON attacks.war_member_id = war_members.id " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "WHERE war_members.member_id = :memberId AND war_events.type = :type " +
            "AND war_events.created_at >= :startInclusive AND war_events.created_at < :endExclusive " +
            "ORDER BY attacks.attack_order ASC",
    )
    fun observeByMemberAndTypeRange(
        memberId: Long,
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<AttackEntity>>
}
