package com.cocwar.next.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.cocwar.next.data.local.entity.MemberOperationEntity
import kotlinx.coroutines.flow.Flow

/**
 * 成员身份操作记录 DAO（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 只追加、不修改、不删除：历史记录是「当时发生了什么」的快照，
 * 即使 source `Member` 已被合并删除也必须保留（因此本表不建外键）。
 */
@Dao
interface MemberOperationDao {

    /** 自增主键由 SQLite 分配；写入后返回记录 id。 */
    @Insert
    suspend fun insert(entity: MemberOperationEntity): Long

    /** 操作历史（FR-6.10）：`created_at` 倒序、同时间按自增 id 倒序，稳定可测。 */
    @Query("SELECT * FROM member_operations ORDER BY created_at DESC, id DESC")
    fun observeAll(): Flow<List<MemberOperationEntity>>

    /** 一次性读取（测试 / 影响面校验用，顺序与 [observeAll] 一致）。 */
    @Query("SELECT * FROM member_operations ORDER BY created_at DESC, id DESC")
    suspend fun getAllOrdered(): List<MemberOperationEntity>

    @Query("SELECT COUNT(*) FROM member_operations")
    suspend fun countAll(): Int
}
