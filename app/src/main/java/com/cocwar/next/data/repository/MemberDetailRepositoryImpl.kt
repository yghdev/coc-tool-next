package com.cocwar.next.data.repository

import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.domain.di.DefaultDispatcher
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberDetailData
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberMonthData
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.stats.MemberStatsCalculator
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * 成员详情只读查询（PRD FR-6.5 / P1）。
 *
 * `getDetail`：一次事务内读取四份数据，保证「成员 / 在册 / 参战记录数 / 首次参战」来自同一快照：
 * - `rosterEntry`：在册信息（离队为 null）；
 * - `warRecordCount`：该身份的参战记录行数（= 参战场次）；
 * - `firstWarCreatedAt`：入册时间未知时的「首次参战」兜底（FR-6.5 明确标注为推导值）；
 * - `pendingWarRecordCount`：身份关联待确认的条数（FR-1.10）。
 *
 * `observeMemberMonth`：成员详情页的月度轻量读——三路查询都只取**该成员**的行
 * （事件行只取该成员参战的场次），配合 `MemberStatsCalculator.calculateForMember`
 * 产出单成员口径，避免为取一行而订阅全月统计管线。
 *
 * 实现只读，不写库；UI 只依赖 domain 接口，不接触 DAO。
 */
@Singleton
class MemberDetailRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
    private val warMemberDao: WarMemberDao,
    private val warEventDao: WarEventDao,
    private val attackDao: AttackDao,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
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

    override fun observeMemberMonth(
        memberId: Long,
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<MemberMonthData?> {
        val range = MonthWindow.range(year, month)
        val start = range.startInclusiveMillis
        val end = range.endExclusiveMillis
        val memberRows = combine(
            warEventDao.observeByMemberAndTypeRangeAscending(
                memberId = memberId,
                type = type.wireValue,
                startInclusive = start,
                endExclusive = end,
            ),
            warMemberDao.observeByMemberAndTypeRange(
                memberId = memberId,
                type = type.wireValue,
                startInclusive = start,
                endExclusive = end,
            ),
            attackDao.observeByMemberAndTypeRange(
                memberId = memberId,
                type = type.wireValue,
                startInclusive = start,
                endExclusive = end,
            ),
            warEventDao.observeCountByTypeAndRange(
                type = type.wireValue,
                startInclusive = start,
                endExclusive = end,
            ),
            memberDao.observeById(memberId),
        ) { eventEntities, warMemberEntities, attackEntities, eventCount, memberEntity ->
            Triple(
                EventDetailAssembler.assembleMany(eventEntities, warMemberEntities, attackEntities),
                eventCount,
                memberEntity?.let(MemberMapper::toDomain),
            )
        }
        return combine(
            memberRows,
            // 花名册与统计页共用同一读路径：在册状态变化时行存在口径实时跟随。
            rosterDao.observeAll().map { rows -> rows.map(RosterMapper::toDomain) },
        ) { (details, eventCount, member), roster ->
            MemberStatsCalculator.calculateForMember(
                memberId = memberId,
                type = type,
                details = details,
                totalEventCount = eventCount,
                member = member,
                roster = roster,
            )?.let { MemberMonthData(stats = it, totalEventCount = eventCount) }
        }.flowOn(defaultDispatcher)
    }
}
