package com.cocwar.next.data.repository

import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.MemberOperationDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.MemberOperationMapper
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.MemberEventHistory
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.PendingIdentityRecord
import com.cocwar.next.domain.repository.IdentityRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 成员身份管理只读查询实现（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 所有查询都是一次 SQL / 一次 Flow，不让 UI 逐成员或逐场 N+1：
 * - 待确认清单：`war_members(pending)` JOIN 场次与身份；
 * - 合并影响面：两次计数 + 一次「同场场次名」JOIN；
 * - 合并建议输入：一条 `(member_id, event_id)` DISTINCT 查询后在内存分组。
 *
 * 本类只读，不写库；写路径见 [IdentityCommandRepositoryImpl]。
 */
@Singleton
class IdentityRepositoryImpl @Inject constructor(
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
    private val warMemberDao: WarMemberDao,
    private val memberOperationDao: MemberOperationDao,
) : IdentityRepository {

    override fun observePendingIdentities(): Flow<List<PendingIdentityRecord>> =
        warMemberDao.observePendingIdentityRows().map { rows ->
            rows.map { row ->
                PendingIdentityRecord(
                    warMemberId = row.warMemberId,
                    eventId = row.eventId,
                    eventName = row.eventName,
                    eventCreatedAt = row.eventCreatedAt,
                    rank = row.rank,
                    playerName = row.playerName,
                    memberId = row.memberId,
                    memberName = row.memberName,
                )
            }
        }

    override fun observeOperations(): Flow<List<IdentityOperation>> =
        memberOperationDao.observeAll().map { entities -> entities.map(MemberOperationMapper::toDomain) }

    override suspend fun getRenameImpact(memberId: Long): MemberOperationImpact? {
        val member = memberDao.getById(memberId) ?: return null
        return MemberOperationImpact(
            member = MemberMapper.toDomain(member),
            inRoster = rosterDao.getEntry(memberId) != null,
            warRecordCount = warMemberDao.countByMemberId(memberId),
            pendingRecordCount = warMemberDao.countPendingByMemberId(memberId),
        )
    }

    override suspend fun getMergeImpact(
        sourceMemberId: Long,
        targetMemberId: Long,
    ): MergeImpact? {
        val source = memberDao.getById(sourceMemberId) ?: return null
        val target = memberDao.getById(targetMemberId) ?: return null
        return MergeImpact(
            source = MemberMapper.toDomain(source),
            target = MemberMapper.toDomain(target),
            sourceWarRecordCount = warMemberDao.countByMemberId(sourceMemberId),
            targetWarRecordCount = warMemberDao.countByMemberId(targetMemberId),
            sourceInRoster = rosterDao.getEntry(sourceMemberId) != null,
            targetInRoster = rosterDao.getEntry(targetMemberId) != null,
            coOccurringEventNames = warMemberDao.getCoOccurringEventNames(sourceMemberId, targetMemberId),
        )
    }

    override suspend fun getMemberEventHistories(): List<MemberEventHistory> {
        val eventIdsByMember = warMemberDao.getMemberEventRows()
            .groupBy({ it.memberId }, { it.eventId })
            .mapValues { (_, eventIds) -> eventIds.toSet() }
        return memberDao.getAllOrdered().map { entity ->
            MemberEventHistory(
                member = MemberMapper.toDomain(entity),
                eventIds = eventIdsByMember[entity.id].orEmpty(),
            )
        }
    }
}
