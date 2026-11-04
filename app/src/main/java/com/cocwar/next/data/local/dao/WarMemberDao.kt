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

    /** 自增主键由 SQLite 分配，返回值用于回填进攻的 `war_member_id`。 */
    @Insert
    suspend fun insert(entity: WarMemberEntity): Long
}
