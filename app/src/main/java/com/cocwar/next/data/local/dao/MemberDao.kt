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

    @Query("SELECT * FROM members WHERE `key` = :key LIMIT 1")
    suspend fun getByKey(key: String): MemberEntity?

    @Query("SELECT * FROM members WHERE canonical_name = :canonicalName LIMIT 1")
    suspend fun findByCanonicalName(canonicalName: String): MemberEntity?

    /** 自增主键由 SQLite 分配，返回值即新身份的 `id`。 */
    @Insert
    suspend fun insert(entity: MemberEntity): Long

    /** 仍被参战记录引用时外键 RESTRICT 会拒绝删除（PRD 4.2.6）。 */
    @Query("DELETE FROM members WHERE id = :memberId")
    suspend fun deleteById(memberId: Long): Int
}
