package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.cocwar.next.data.local.entity.RosterEntryEntity
import kotlinx.coroutines.flow.Flow

/**
 * 花名册 DAO（PRD 4.2.5 / FR-6.1）。
 *
 * 提供 `RosterEntry ⋈ Member` 的联表读模型：花名册页展示的是「在册的人」，
 * 只有 Member 没有 RosterEntry = 已离队（PRD 4.2.5 / 4.8）。
 * 排序由上层按「职位等级 → sortOrder」决定（PRD 6.5）；DAO 只保证 `sortOrder` 升序，
 * 便于上层稳定归并，不在 SQL 里硬编码职位等级（等级是 domain 的 [com.cocwar.next.domain.model.Role.order]）。
 */
@Dao
interface RosterDao {

    @Transaction
    @Query("SELECT * FROM roster_entries ORDER BY sort_order ASC")
    fun observeAll(): Flow<List<RosterEntryWithMember>>

    @Query("SELECT COUNT(*) FROM roster_entries")
    fun observeCount(): Flow<Int>

    @Query("SELECT * FROM roster_entries WHERE member_id = :memberId LIMIT 1")
    suspend fun getEntry(memberId: Long): RosterEntryEntity?

    /**
     * 新增在册记录。`member_id` 主键、`sort_order` 唯一索引或外键冲突时由数据库直接报错，
     * 不用 `INSERT OR IGNORE` 语义（那会把冲突静默吞掉，用户以为加人成功但花名册没变化）。
     */
    @Insert
    suspend fun insert(entity: RosterEntryEntity): Long

    /** 更新在册记录（以 `member_id` 为主键）；唯一性与取值域同样交给数据库校验。 */
    @Update
    suspend fun update(entity: RosterEntryEntity)

    @Query("DELETE FROM roster_entries WHERE member_id = :memberId")
    suspend fun deleteEntry(memberId: Long): Int

    /** 间隔分配下一个 `sortOrder` 的起点（PRD 4.2.6 / FR-6.2）；空表返回 null。 */
    @Query("SELECT MAX(sort_order) FROM roster_entries")
    suspend fun maxSortOrder(): Int?

    /** 当前在册人数（PRD 4.2.6：手动加人 / 批量替换的 ≤50 校验）。 */
    @Query("SELECT COUNT(*) FROM roster_entries")
    suspend fun countAll(): Int

    /** 导出/导入：按主键（`member_id`）升序读全部在册条目（确定性，PRD 7.2）。 */
    @Query("SELECT * FROM roster_entries ORDER BY member_id ASC")
    suspend fun getAllOrdered(): List<RosterEntryEntity>
}
