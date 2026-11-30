package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.cocwar.next.data.local.entity.MemberEntity
import kotlinx.coroutines.flow.Flow

/**
 * 成员身份 DAO（PRD 4.2.2）。
 *
 * 身份一律按 `id` / `key` 操作；名字只用于创建与展示（PRD 4.6）。
 * `key` 与 `canonical_name` 均为唯一索引，重复写入由数据库拒绝。
 */
@Dao
interface MemberDao {

    @Query("SELECT * FROM members ORDER BY id ASC")
    fun observeAll(): Flow<List<MemberEntity>>

    @Query("SELECT COUNT(*) FROM members")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM members WHERE id = :memberId LIMIT 1")
    suspend fun getById(memberId: Long): MemberEntity?

    /** 成员详情页月度轻量读用（FR-6.5）：观察单个身份行，全局改名实时跟随。 */
    @Query("SELECT * FROM members WHERE id = :memberId LIMIT 1")
    fun observeById(memberId: Long): Flow<MemberEntity?>

    @Query("SELECT * FROM members WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): MemberEntity?

    @Query("SELECT * FROM members WHERE canonical_name = :canonicalName LIMIT 1")
    suspend fun findByCanonicalName(canonicalName: String): MemberEntity?

    /** 同名成员列表（按 id 稳定排序）；展示/候选必须用列表，不能取 LIMIT 1。 */
    @Query("SELECT * FROM members WHERE canonical_name = :canonicalName ORDER BY id ASC")
    suspend fun findAllByCanonicalName(canonicalName: String): List<MemberEntity>

    /**
     * 全局改名（PRD FR-6.6）：只改 `Member.canonical_name`，历史 `WarMember.rawName` /
     * `playerName` 一律不动；`canonical_name` 允许同名（v3.7），身份只认主键/key。
     */
    @Query("UPDATE members SET canonical_name = :canonicalName WHERE id = :memberId")
    suspend fun updateCanonicalName(memberId: Long, canonicalName: String): Int

    /**
     * 身份候选（PRD FR-1.5 / 4.6.3）：全部身份 + 各自在册状态。
     *
     * 排序固定为「在册优先 → `sort_order` 升序 → `id` 升序」：
     * `(r.member_id IS NULL)` 在 SQLite 里 false = 0、true = 1，因此有在册记录的行排在前面；
     * 离队的行 `sort_order` 为 NULL 排在在册行之后，最后按自增 id 稳定排序。
     * 这个顺序就是 FR-1.5「并列时取 sortOrder 最小者」所依赖的顺序，不能在调用方重排。
     */
    @Query(
        "SELECT m.*, r.sort_order AS roster_sort_order, r.role AS roster_role " +
            "FROM members AS m LEFT JOIN roster_entries AS r ON r.member_id = m.id " +
            "ORDER BY (r.member_id IS NULL) ASC, r.sort_order ASC, m.id ASC",
    )
    suspend fun getIdentityCandidates(): List<MemberIdentityRow>

    /** 自增主键由 SQLite 分配，返回值即新身份的 `id`。 */
    @Insert
    suspend fun insert(entity: MemberEntity): Long

    /** 仍被参战记录引用时外键 RESTRICT 会拒绝删除（PRD 4.2.6）。 */
    @Query("DELETE FROM members WHERE id = :memberId")
    suspend fun deleteById(memberId: Long): Int

    // ---------------------------------------------------------------------
    // 备份（PRD 7.2 / FR-8.1 / FR-8.2）
    // ---------------------------------------------------------------------

    /** 导出/导入身份匹配：按主键升序读全部身份（确定性；`成员ID` = `Member.key`）。 */
    @Query("SELECT * FROM members ORDER BY id ASC")
    suspend fun getAllOrdered(): List<MemberEntity>

    /**
     * 「清空后导入」隐藏维护动作（PRD FR-8.2 / FR-8.8）：删除全部身份。
     * 调用前必须先删空 `war_events`（否则外键 RESTRICT 拒绝）；在册记录 CASCADE 删除。
     */
    @Query("DELETE FROM members")
    suspend fun deleteAll(): Int
}
