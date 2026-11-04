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
}
