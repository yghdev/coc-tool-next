package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import kotlinx.coroutines.flow.Flow

/**
 * 花名册数据入口（Domain 层接口，实现在 data 层）。
 *
 * 花名册 = `RosterEntry ⋈ Member`；离队 = 删除在册记录，Member 与历史保留（PRD 4.8）。
 */
interface RosterRepository {

    /** 全部在册成员（未排序；展示排序由 UI/领域排序规则决定）。 */
    fun observeRoster(): Flow<List<RosterMember>>

    fun observeRosterCount(): Flow<Int>

    suspend fun getEntry(memberId: Long): RosterEntry?

    /** 新增或更新在册记录（以 memberId 为主键）。 */
    suspend fun upsertEntry(entry: RosterEntry)

    suspend fun deleteEntry(memberId: Long)

    /**
     * 用间隔 1024 分配下一个 [RosterEntry.sortOrder]（PRD 4.2.6 / FR-6.2）。
     * 间隔不足时返回需要重排的信号由上层处理（本阶段只分配，不重排全表）。
     */
    suspend fun allocateNextSortOrder(): Int
}
