package com.cocwar.next.data.repository

import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.local.entity.WarMemberEntity
import com.cocwar.next.domain.export.CsvExportAttack
import com.cocwar.next.domain.export.CsvExportEvent
import com.cocwar.next.domain.export.CsvExportMember
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import javax.inject.Inject
import javax.inject.Singleton

/**
 * CSV 导出数据读取实现（PRD FR-3.6 / FR-8.4）。
 *
 * - 只读：不写库、不改任何状态；
 * - 一次加载所需表后在内存分组，**不做 N+1 查询**（全量 5 次查询、单场 4 次查询）；
 * - 成员名用战报内的 `playerName`（历史显示名，不随全局改名变化）；
 * - 职位按 `memberId` 查当前在册记录，查不到（已离队）回退 `MEMBER`（PRD 4.4 铁律）；
 * - 进攻只放**实际存在**的行（≤2），空槽由 domain formatter 补（PRD FR-1.3 / 8.4）。
 */
@Singleton
class CsvExportRepositoryImpl @Inject constructor(
    private val warEventDao: WarEventDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val rosterDao: RosterDao,
    /** 一次导出的多次查询要跑在同一个事务里，必须拿到数据库门面本身（见 [inConsistentRead]）。 */
    private val database: WarToolDatabase,
) : CsvExportRepository {

    override suspend fun loadAllEvents(): List<CsvExportEvent> = inConsistentRead {
        val events = warEventDao.getAllOrdered()
        if (events.isEmpty()) return@inConsistentRead emptyList()
        val membersByEventId = warMemberDao.getAllOrdered().groupBy { it.eventId }
        val attacksByWarMemberId = attackDao.getAllOrdered().groupBy { it.warMemberId }
        val roleByMemberId = rosterRoleByMemberId()
        events
            // 导出排序契约：事件 createdAt 升序，同一时间按 id 稳定（PRD FR-8.4 / 6.5）。
            .sortedWith(compareBy<WarEventEntity> { it.createdAt }.thenBy { it.id })
            .map { event ->
                toExportEvent(
                    event = event,
                    warMembers = membersByEventId[event.id].orEmpty(),
                    attacksByWarMemberId = attacksByWarMemberId,
                    roleByMemberId = roleByMemberId,
                )
            }
    }

    override suspend fun loadEvent(eventId: String): CsvExportEvent? = inConsistentRead {
        val event = warEventDao.getById(eventId) ?: return@inConsistentRead null
        val warMembers = warMemberDao.getByEvent(eventId)
        // 单场进攻按 event JOIN 取（DAO 已按 rank/attack_order 排序），一次查询完成。
        val attacksByWarMemberId = attackDao.getByEvent(eventId).groupBy { it.warMemberId }
        toExportEvent(
            event = event,
            warMembers = warMembers,
            attacksByWarMemberId = attacksByWarMemberId,
            roleByMemberId = rosterRoleByMemberId(),
        )
    }

    /**
     * 把一次导出所需的多次查询放进**一个** Room 事务（PRD FR-8.4 快照一致性）。
     *
     * 全量导出读 4 张表、单场导出读 4 次；拆开读时并发写入会让 CSV 出现
     * 「成员是新行、进攻是旧行」的半新半旧数据。事务只包查询与内存组装，写文件在事务外。
     * 用 `androidx.room.withTransaction`（单连接事务）而不是逐个 DAO 调用。
     */
    private suspend fun <T> inConsistentRead(block: suspend () -> T): T =
        database.withTransaction { block() }

    private suspend fun rosterRoleByMemberId(): Map<Long, Role> =
        rosterDao.getAllOrdered().associate { entry -> entry.memberId to roleOf(entry) }

    private fun roleOf(entry: RosterEntryEntity): Role =
        Role.fromWire(entry.role) ?: Role.MEMBER

    private fun toExportEvent(
        event: WarEventEntity,
        warMembers: List<WarMemberEntity>,
        attacksByWarMemberId: Map<Long, List<AttackEntity>>,
        roleByMemberId: Map<Long, Role>,
    ): CsvExportEvent = CsvExportEvent(
        id = event.id,
        name = event.name,
        type = requireNotNull(WarType.fromWire(event.type)) {
            "战报类型出现非法取值：${event.type}（PRD 4.2.1）"
        },
        createdAt = event.createdAt,
        members = warMembers
            .sortedBy { it.rank }
            .map { warMember ->
                CsvExportMember(
                    rank = warMember.rank,
                    // 导出用当场展示名（历史名字），不是 Member.canonicalName（PRD 4.6.2）。
                    name = warMember.playerName,
                    role = roleByMemberId[warMember.memberId] ?: Role.MEMBER,
                    totalStars = warMember.totalStars,
                    attacks = attacksByWarMemberId[warMember.id].orEmpty()
                        .sortedBy { it.attackOrder }
                        .map { attack ->
                            CsvExportAttack(
                                destruction = attack.destruction,
                                opponentRank = attack.opponentRank,
                            )
                        },
                )
            },
    )
}
