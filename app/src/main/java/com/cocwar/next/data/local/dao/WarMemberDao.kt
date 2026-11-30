package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.cocwar.next.data.local.entity.WarMemberEntity
import kotlinx.coroutines.flow.Flow

/**
 * 参战记录 DAO（PRD 4.2.3）。
 *
 * 详情页按 `rank` 升序 = 游戏截图行序（PRD 6.5），不在读取时重排。
 */
@Dao
interface WarMemberDao {

    @Query("SELECT * FROM war_members WHERE event_id = :eventId ORDER BY rank ASC")
    fun observeByEvent(eventId: String): Flow<List<WarMemberEntity>>

    @Query("SELECT * FROM war_members WHERE event_id = :eventId ORDER BY rank ASC")
    suspend fun getByEvent(eventId: String): List<WarMemberEntity>

    /**
     * 列表页成员数（PRD FR-2.1）：一次 GROUP BY 取全月各场人数，替代逐场读详情。
     *
     * 用 `IN (:eventIds)` 而不是 JOIN 月窗口：调用方已经拿到当月的场次 id，
     * 这里只做聚合，SQL 简单、命中 `event_id` 索引。
     */
    @Query(
        "SELECT event_id AS eventId, COUNT(*) AS memberCount FROM war_members " +
            "WHERE event_id IN (:eventIds) GROUP BY event_id",
    )
    suspend fun countByEventIds(eventIds: List<String>): List<EventMemberCountRow>

    @Query("SELECT * FROM war_members WHERE id = :warMemberId LIMIT 1")
    suspend fun getById(warMemberId: Long): WarMemberEntity?

    /**
     * 本场改名（PRD FR-3.3 / 4.8）：同时改 `player_name` 与 `raw_name`。
     *
     * 「本场改名」视为「这条记录当时就应该是这个名字」，所以原始名一起改；
     * 与「全局改名」只改 `Member.canonical_name`、不动历史记录严格区分。
     * 同场重名的拒绝由 Repository 在事务内先查后写（唯一索引只是兜底）。
     */
    @Query(
        "UPDATE war_members SET player_name = :playerName, raw_name = :rawName " +
            "WHERE id = :warMemberId",
    )
    suspend fun updatePlayerNameAndRawName(
        warMemberId: Long,
        playerName: String,
        rawName: String,
    ): Int

    /**
     * 身份纠正（PRD FR-1.10 / 4.6.3）：只改 `member_id` 与 `link_status`，
     * `raw_name` / `player_name` / `rank` / `total_stars` 与进攻数据一律不动。
     */
    @Query(
        "UPDATE war_members SET member_id = :memberId, link_status = :linkStatus " +
            "WHERE id = :warMemberId",
    )
    suspend fun updateMemberIdAndLinkStatus(
        warMemberId: Long,
        memberId: Long,
        linkStatus: String,
    ): Int

    /** 自增主键由 SQLite 分配，返回值用于回填进攻的 `war_member_id`。 */
    @Insert
    suspend fun insert(entity: WarMemberEntity): Long

    /** 导出：按自增主键升序读全部参战记录（`members.csv` 行序确定性，PRD 7.2）。 */
    @Query("SELECT * FROM war_members ORDER BY id ASC")
    suspend fun getAllOrdered(): List<WarMemberEntity>

    /**
     * 统计 / 联赛赛季聚合读（避免 UI 逐场 N+1）：一次取出指定类型 + 月份窗口内**全部**参战记录。
     *
     * JOIN `war_events` 过滤 `type` 与 `created_at`（左闭右开，PRD 6.10）；
     * 行序按 `rank` 升序，具体按事件分组由 Repository 完成（见 `EventDetailAssembler`）。
     */
    @Query(
        "SELECT war_members.* FROM war_members " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "WHERE war_events.type = :type " +
            "AND war_events.created_at >= :startInclusive AND war_events.created_at < :endExclusive " +
            "ORDER BY war_members.rank ASC",
    )
    fun observeByTypeAndRange(
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<WarMemberEntity>>

    /**
     * 成员详情页月度轻量读（FR-6.5）：该成员在指定类型 + 月窗口内的参战行。
     * JOIN `war_events` 过滤 `type` 与 `created_at`（左闭右开，PRD 6.10）；
     * 按事件分组与成员排序由 Repository 完成（见 `EventDetailAssembler`）。
     */
    @Query(
        "SELECT war_members.* FROM war_members " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "WHERE war_members.member_id = :memberId AND war_events.type = :type " +
            "AND war_events.created_at >= :startInclusive AND war_events.created_at < :endExclusive " +
            "ORDER BY war_members.rank ASC",
    )
    fun observeByMemberAndTypeRange(
        memberId: Long,
        type: String,
        startInclusive: Long,
        endExclusive: Long,
    ): Flow<List<WarMemberEntity>>

    // ---------------------------------------------------------------------
    // 成员详情（PRD FR-6.5）：UI 只调用 MemberDetailRepository，不直接碰 DAO。
    // ---------------------------------------------------------------------

    /** 该身份的参战记录行数（= 参战场次）。 */
    @Query("SELECT COUNT(*) FROM war_members WHERE member_id = :memberId")
    suspend fun countByMemberId(memberId: Long): Int

    /**
     * 「首次参战」兜底值（FR-6.5）：关联战报的最早业务时间。
     * 无参战记录时返回 null（界面显示「暂无记录」，不猜）。
     */
    @Query(
        "SELECT MIN(war_events.created_at) FROM war_members " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "WHERE war_members.member_id = :memberId",
    )
    suspend fun firstWarCreatedAt(memberId: Long): Long?

    /** 待确认身份关联的参战记录数（PRD FR-1.10 / FR-6.5）。 */
    @Query(
        "SELECT COUNT(*) FROM war_members WHERE member_id = :memberId AND link_status = 'pending'",
    )
    suspend fun countPendingByMemberId(memberId: Long): Int

    // ---------------------------------------------------------------------
    // 身份管理（PRD FR-6.6 / 6.7 / 6.10）：一次 JOIN 拿全，避免 UI N+1。
    // ---------------------------------------------------------------------

    /**
     * 待确认清单（FR-6.10）：pending 参战记录 JOIN 场次与当前关联身份，
     * 场次 `created_at` 倒序（最近的场在前）、同场 `rank` 升序（= 游戏行序）。
     */
    @Query(
        "SELECT war_members.id AS war_member_id, war_members.event_id AS event_id, " +
            "war_events.name AS event_name, war_events.created_at AS event_created_at, " +
            "war_members.rank AS member_rank, war_members.player_name AS player_name, " +
            "war_members.member_id AS member_id, members.canonical_name AS member_name " +
            "FROM war_members " +
            "INNER JOIN war_events ON war_members.event_id = war_events.id " +
            "LEFT JOIN members ON war_members.member_id = members.id " +
            "WHERE war_members.link_status = 'pending' " +
            "ORDER BY war_events.created_at DESC, war_members.rank ASC",
    )
    fun observePendingIdentityRows(): Flow<List<PendingIdentityRow>>

    /**
     * 合并冲突检测（FR-6.7）：source 与 target **同时出现**的场次名（去重、按名升序）。
     * 非空即禁止合并——一个真实成员不可能在同一场里出现两次。
     */
    @Query(
        "SELECT DISTINCT war_events.name FROM war_members AS source_rows " +
            "INNER JOIN war_members AS target_rows ON source_rows.event_id = target_rows.event_id " +
            "INNER JOIN war_events ON source_rows.event_id = war_events.id " +
            "WHERE source_rows.member_id = :sourceMemberId AND target_rows.member_id = :targetMemberId " +
            "ORDER BY war_events.name ASC",
    )
    suspend fun getCoOccurringEventNames(sourceMemberId: Long, targetMemberId: Long): List<String>

    /**
     * 合并动作（FR-6.7 第 1 步）：把 source 的全部参战记录改挂到 target。
     * 返回受影响行数；同场冲突必须由调用方在事务内先查（唯一索引只是兜底）。
     */
    @Query("UPDATE war_members SET member_id = :targetMemberId WHERE member_id = :sourceMemberId")
    suspend fun moveWarMembersToTarget(sourceMemberId: Long, targetMemberId: Long): Int

    /**
     * 合并建议输入（FR-6.10）：一次取全部 `(member_id, event_id)` DISTINCT 对，
     * 由 Repository 按 memberId 分组，避免逐成员查询。
     */
    @Query(
        "SELECT DISTINCT member_id, event_id FROM war_members ORDER BY member_id ASC, event_id ASC",
    )
    suspend fun getMemberEventRows(): List<MemberEventRow>
}
