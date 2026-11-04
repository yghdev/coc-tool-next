package com.cocwar.next.data.repository

import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.domain.repository.MemberDetailData
import com.cocwar.next.domain.repository.MemberDetailRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 成员详情只读查询（PRD FR-6.5 / P1）。
 *
 * 一次事务内读取四份数据，保证「成员 / 在册 / 参战记录数 / 首次参战」来自同一快照：
 * - `rosterEntry`：在册信息（离队为 null）；
 * - `warRecordCount`：该身份的参战记录行数（= 参战场次）；
 * - `firstWarCreatedAt`：入册时间未知时的「首次参战」兜底（FR-6.5 明确标注为推导值）；
 * - `pendingWarRecordCount`：身份关联待确认的条数（FR-1.10）。
 *
 * 实现只读，不写库；UI 只依赖 domain 接口，不接触 DAO。
 */
@Singleton
class MemberDetailRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
    private val warMemberDao: WarMemberDao,
) : MemberDetailRepository {

    override suspend fun getDetail(memberId: Long): MemberDetailData? = database.withTransaction {
        val memberEntity = memberDao.getById(memberId) ?: return@withTransaction null
        MemberDetailData(
            member = MemberMapper.toDomain(memberEntity),
            rosterEntry = rosterDao.getEntry(memberId)?.let(RosterMapper::toDomain),
            warRecordCount = warMemberDao.countByMemberId(memberId),
            firstWarCreatedAt = warMemberDao.firstWarCreatedAt(memberId),
            pendingWarRecordCount = warMemberDao.countPendingByMemberId(memberId),
        )
    }
}
