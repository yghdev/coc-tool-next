package com.cocwar.next.data.repository

import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.repository.DuplicateWarEventException
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarEventValidationException
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.war.WarAggregateRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 战报仓储实现（PRD 4.2.1 / 6.9 / 6.10 / 8.2）。
 *
 * 写路径的铁律：`saveWarEvent` 的「校验 → 插事件 → 插成员 → 插进攻 → 重算汇总」
 * 全部在**同一个事务**里完成，任何一步失败整体回滚，不允许留下半场战报（PRD 8.2）。
 */
@Singleton
class WarEventRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val warEventDao: WarEventDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
) : WarEventRepository {

    override fun observeEvents(): Flow<List<WarEvent>> =
        warEventDao.observeAll().map { entities -> entities.map(WarEventMapper::toDomain) }

    /** 东八区自然月窗口（PRD 6.10）：左闭右开，不受设备时区影响。 */
    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> {
        val range = MonthWindow.range(year, month)
        return warEventDao
            .observeInRange(range.startInclusiveMillis, range.endExclusiveMillis)
            .map { entities -> entities.map(WarEventMapper::toDomain) }
    }

    override fun observeEventCount(): Flow<Int> = warEventDao.observeCount()

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> = combine(
        warEventDao.observeById(eventId),
        warMemberDao.observeByEvent(eventId),
        attackDao.observeByEvent(eventId),
    ) { eventEntity, memberEntities, attackEntities ->
        if (eventEntity == null) {
            null
        } else {
            val attacksByMember: Map<Long, List<Attack>> = attackEntities
                .groupBy { entity -> entity.warMemberId }
                .mapValues { (_, entities) -> entities.map(AttackMapper::toDomain) }
            // DAO 已按 rank 升序返回；这里保持顺序，不重排（PRD 6.5）。
            val members: List<WarMemberWithAttacks> = memberEntities.map { entity ->
                val warMember: WarMember = WarMemberMapper.toDomain(entity)
                WarMemberWithAttacks(
                    warMember = warMember,
                    attacks = attacksByMember[warMember.id].orEmpty(),
                )
            }
            WarEventDetail(event = WarEventMapper.toDomain(eventEntity), members = members)
        }
    }

    override suspend fun getByExternalKey(externalKey: String): WarEvent? =
        warEventDao.getByExternalKey(externalKey)?.let(WarEventMapper::toDomain)

    override suspend fun saveWarEvent(
        event: WarEvent,
        warMembers: List<WarMemberWithAttacks>,
    ) {
        database.withTransaction {
            // PRD FR-1.6：先做聚合校验，有 error 级违规直接拒绝，任何数据都不落库。
            val errors = WarAggregateRules.validate(event, warMembers).filter { it.isError }
            if (errors.isNotEmpty()) {
                throw WarEventValidationException(errors)
            }

            // PRD 4.2.1 / FR-8.2：externalKey 是重复导入幂等的根基，冲突不允许静默覆盖。
            if (warEventDao.getByExternalKey(event.externalKey) != null) {
                throw DuplicateWarEventException(event.externalKey)
            }

            warEventDao.insert(WarEventMapper.toEntity(event))

            // 参战记录必须先落库拿到自增 id，进攻才能引用它；写入后回填真实 id。
            warMembers.forEach { memberWithAttacks ->
                val persistedWarMemberId = warMemberDao.insert(
                    WarMemberMapper.toEntity(memberWithAttacks.warMember),
                )
                memberWithAttacks.attacks.forEach { attack ->
                    // 写路径以刚插入的 war_member id 为准（入参 Attack.id 允许为 0）。
                    attackDao.insert(AttackMapper.toEntity(attack.copy(warMemberId = persistedWarMemberId)))
                }
            }

            // PRD 6.9：汇总字段是推导值，保存后用同一函数重算，避免出现两个不同的「总星数」。
            val summary = WarAggregateRules.recomputeSummary(event, warMembers)
            warEventDao.update(WarEventMapper.toEntity(summary))
        }
    }

    /** 删除战报：参战记录与进攻由外键 CASCADE 删除；Member / 在册记录保留（PRD 4.8）。 */
    override suspend fun deleteEvent(eventId: String) {
        warEventDao.deleteById(eventId)
    }
}
