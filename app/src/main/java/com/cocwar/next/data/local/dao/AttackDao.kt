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

    @Query("SELECT * FROM attacks WHERE war_member_id = :warMemberId ORDER BY attack_order ASC")
    suspend fun getByWarMember(warMemberId: Long): List<AttackEntity>

    @Insert
    suspend fun insert(entity: AttackEntity): Long
}
