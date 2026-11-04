package com.cocwar.next.data.repository

import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.RosterRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 花名册仓储实现（PRD 4.2.5 / 4.2.6 / FR-6.2）。
 *
 * `sortOrder` 采用间隔 1024 分配：每次取当前最大值 + 1024，避免每次插入都重排全表；
 * 间隔耗尽后的全表重排属于 FR-6.2 的后续交互逻辑，本阶段只负责分配（PRD 4.2.6）。
 */
@Singleton
class RosterRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val rosterDao: RosterDao,
) : RosterRepository {

    override fun observeRoster(): Flow<List<RosterMember>> =
        rosterDao.observeAll().map { rows -> rows.map(RosterMapper::toDomain) }

    override fun observeRosterCount(): Flow<Int> = rosterDao.observeCount()

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        rosterDao.getEntry(memberId)?.let(RosterMapper::toDomain)

    /**
     * 新增或更新在册记录（以 [RosterEntry.memberId] 为主键）。
     *
     * 刻意不用 Room 的 `@Upsert`：它的 `INSERT OR IGNORE` 语义会把「另一个成员已占用该
     * sortOrder」这类唯一冲突静默吞掉（插入被忽略、更新又不命中主键），用户会以为加人成功
     * 但花名册没变化。这里在事务内先查后写，让数据库唯一索引/触发器正常报错（PRD 4.2.6）。
     */
    override suspend fun upsertEntry(entry: RosterEntry) {
        database.withTransaction {
            val entity = RosterMapper.toEntity(entry)
            if (rosterDao.getEntry(entry.memberId) == null) {
                rosterDao.insert(entity)
            } else {
                rosterDao.update(entity)
            }
        }
    }

    override suspend fun deleteEntry(memberId: Long) {
        rosterDao.deleteEntry(memberId)
    }

    /**
     * 下一个 `sortOrder` = 当前最大值 + [SORT_ORDER_GAP]；空表从 [SORT_ORDER_GAP] 开始。
     * 读取最大值放在事务内，与写入串行化，避免并发分配出重复值（`sort_order` 还有唯一索引兜底）。
     */
    override suspend fun allocateNextSortOrder(): Int = database.withTransaction {
        (rosterDao.maxSortOrder() ?: 0) + SORT_ORDER_GAP
    }

    companion object {
        /** PRD 4.2.6 / FR-6.2：间隔分配步长。 */
        const val SORT_ORDER_GAP: Int = 1024
    }
}
