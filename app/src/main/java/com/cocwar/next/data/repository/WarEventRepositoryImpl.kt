package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.core.platform.capture.TraceStore
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.DuplicateWarEventException
import com.cocwar.next.domain.repository.ImportCommitException
import com.cocwar.next.domain.repository.MemberAlreadyInEventException
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarEventValidationException
import com.cocwar.next.domain.repository.WarMemberNameConflictException
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.imports.DuplicateImportDetector
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.war.WarAggregateRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 战报仓储实现（PRD 4.2.1 / 6.9 / 6.10 / 8.2）。
 *
 * 写路径的铁律：所有多表写入都在**同一个事务**里完成，任何一步失败整体回滚，
 * 不允许留下半场战报（PRD 8.2）。读路径的排序由 DAO 的 `ORDER BY` 保证
 * （详情成员 = `rank` 升序，PRD 6.5）。
 */
@Singleton
class WarEventRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val warEventDao: WarEventDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val memberDao: MemberDao,
    private val traceDao: RecognitionTraceDao,
    private val store: TraceStore,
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
            EventDetailAssembler.assemble(eventEntity, memberEntities, attackEntities)
        }
    }

    override suspend fun getByExternalKey(externalKey: String): WarEvent? =
        warEventDao.getByExternalKey(externalKey)?.let(WarEventMapper::toDomain)

    /**
     * 阶段3A：截图批次 → 「第 N 场」只读映射（口径见 [ImportedBatchOrdinals]）。
     *
     * 单表只读查询，不需要事务；`source_batch_id` 上有 UNIQUE 索引，天然「一批次一场」。
     */
    override suspend fun importedBatches(): Map<String, Int> =
        ImportedBatchOrdinals.compute(warEventDao.getAllAscending())

    /**
     * 导入查重签名（PRD FR-1.7）：同类型、同东八区自然日的已有战报 + 本场成员原始名。
     * 只读查询；查重阈值与 Jaccard 计算在 domain 纯规则中。
     */
    override suspend fun findEventSignaturesOnDay(
        type: WarType,
        epochMillis: Long,
    ): List<EventSignature> {
        val day = DuplicateImportDetector.dayOf(epochMillis)
        val startInclusive = day.atStartOfDay(DuplicateImportDetector.OFFSET).toInstant().toEpochMilli()
        val endExclusive = day.plusDays(1)
            .atStartOfDay(DuplicateImportDetector.OFFSET)
            .toInstant()
            .toEpochMilli()
        val events = warEventDao.getInRange(startInclusive, endExclusive)
            .filter { it.type == type.wireValue }
        return events.map { entity ->
            val rawNames = warMemberDao.getByEvent(entity.id).map { it.rawName }.toSet()
            EventSignature(
                eventId = entity.id,
                eventName = entity.name,
                type = type,
                createdAt = entity.createdAt,
                memberRawNames = rawNames,
            )
        }
    }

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

    /**
     * 删除战报：参战记录与进攻由外键 CASCADE 删除；Member / 在册记录保留（PRD 4.8）。
     *
     * 溯源图（PRD FR-7.7 v3.9）：**连索引行一起删**。
     * 本产品是单人小工具，删战报即代表这场的核对需求结束；留着长图只白占空间。
     * 文件删除放在事务**之后**：事务只保证「战报 + 索引行」一致，
     * 文件删失败最多留下一个没人引用的孤儿文件，不会出现「表里没行、详情页还挂着入口」。
     */
    override suspend fun deleteEvent(eventId: String) {
        val traces = database.withTransaction {
            warEventDao.deleteById(eventId)
            val rows = traceDao.rowsOfEvent(eventId)
            traceDao.deleteByEvent(eventId)
            rows
        }
        traces.forEach { store.delete(it.fileName) }
    }

    // ---------------------------------------------------------------------
    // 阶段二（M1）列表 / 详情 / 编辑 / 撤销
    // ---------------------------------------------------------------------

    /** PRD FR-2.1 / 6.10：类型互斥筛选 + 东八区月份窗口，按 createdAt 倒序。 */
    override fun observeEventsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEvent>> {
        val range = MonthWindow.range(year, month)
        return warEventDao
            .observeByTypeAndRange(type.wireValue, range.startInclusiveMillis, range.endExclusiveMillis)
            .map { entities -> entities.map(WarEventMapper::toDomain) }
    }

    /** 列表页成员数批量读（PRD FR-2.1）：一次 GROUP BY，不做逐场 N+1。 */
    override suspend fun getMemberCounts(eventIds: List<String>): Map<String, Int> {
        if (eventIds.isEmpty()) return emptyMap()
        return warMemberDao.countByEventIds(eventIds).associate { it.eventId to it.memberCount }
    }

    /** 一次性完整快照（删除撤销用）：三张表读在同一事务里，避免读到半场数据。 */
    override suspend fun getEventDetail(eventId: String): WarEventDetail? =
        database.withTransaction { loadDetail(eventId) }

    /**
     * M2 统计 / 联赛赛季的聚合读（PRD FR-4 / FR-5 / 6.10）：
     * 一次取全月数据，在数据层组装成「事件 → 成员 → 进攻」的完整详情列表，**不做 N+1**。
     *
     * - 三路 Flow（事件 / 参战 / 进攻）用 month window 的同一组边界过滤，事务提交后任意一张表
     *   变化都会重新发射；
     * - 事件 `createdAt` 升序、同时间按 id 稳定排序；成员 `rank` 升序；进攻 `order` 升序；
     * - `distinctUntilChanged` 合并同一次写入触发的多次重复发射（三张表各自 invalidate），
     *   避免 UI 收到内容相同的重复列表；
     * - 空月份自然得到空列表（PRD 6.10：空月份不是错误，不回落）。
     */
    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> {
        val range = MonthWindow.range(year, month)
        val typeWireValue = type.wireValue
        return combine(
            warEventDao.observeByTypeAndRangeAscending(
                typeWireValue,
                range.startInclusiveMillis,
                range.endExclusiveMillis,
            ),
            warMemberDao.observeByTypeAndRange(
                typeWireValue,
                range.startInclusiveMillis,
                range.endExclusiveMillis,
            ),
            attackDao.observeByTypeAndRange(
                typeWireValue,
                range.startInclusiveMillis,
                range.endExclusiveMillis,
            ),
        ) { eventEntities, memberEntities, attackEntities ->
            EventDetailAssembler.assembleMany(eventEntities, memberEntities, attackEntities)
        }.distinctUntilChanged()
    }

    /**
     * 改战报名（PRD FR-3.1 / 4.3）：
     * - 空白直接拒绝；
     * - 新名是标准 SAABBCC ⇒ 同步重算 `type` / `round`；
     * - 自定义名允许，保留原 `type` / `round`。
     */
    override suspend fun renameEvent(eventId: String, newName: String) {
        val trimmed = newName.trim()
        require(trimmed.isNotEmpty()) { "战报名不能为空" }
        database.withTransaction {
            val entity = requireNotNull(warEventDao.getById(eventId)) { "战报不存在：$eventId" }
            val standard = WarNaming.parse(trimmed)
            val renamed = if (standard == null) {
                entity.copy(name = trimmed)
            } else {
                entity.copy(
                    name = trimmed,
                    type = standard.type.wireValue,
                    // PRD 4.2.1：war ⇒ round = 0；league ⇒ round = 第 N 场（1..7）。
                    round = if (standard.type == WarType.WAR) 0 else standard.sequence,
                )
            }
            warEventDao.update(renamed)
        }
    }

    /** 改业务日期（PRD FR-3.1）：归档月份只看 `createdAt` 的东八区自然月。 */
    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        require(createdAt > 0L) { "createdAt 必须是正数毫秒时间戳：$createdAt" }
        database.withTransaction {
            val entity = requireNotNull(warEventDao.getById(eventId)) { "战报不存在：$eventId" }
            warEventDao.update(entity.copy(createdAt = createdAt))
        }
    }

    /**
     * 编辑一次进攻（PRD FR-3.4）：
     * 只改 `destruction` / `opponentRank`，**不反推星数**（`totalStars` 来自游戏显示值）；
     * 保存后在同一事务内按 PRD 6.9 重算该场 `clanTotalStars` / `clanTotalDestruction`。
     */
    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        require(destruction in 0..100) { "摧毁率必须为 0..100：$destruction" }
        require(opponentRank == null || opponentRank in 1..50) {
            "对手序号必须为 1..50 或 null：$opponentRank"
        }
        database.withTransaction {
            val attack = requireNotNull(attackDao.getById(attackId)) { "进攻不存在：$attackId" }
            attackDao.updateDestructionAndOpponentRank(attackId, destruction, opponentRank)
            val warMember = requireNotNull(warMemberDao.getById(attack.warMemberId)) {
                "进攻所属参战记录不存在：${attack.warMemberId}"
            }
            recomputeSummary(warMember.eventId)
        }
    }

    /**
     * 本场改名（PRD FR-3.3 / RL-2）：
     * 新名字在本场已存在 ⇒ [WarMemberNameConflictException]，不改任何数据
     * （绝不自动加编号、也不合并两个人）；成功时同时改 `playerName` 与 `rawName`。
     */
    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        val trimmed = newPlayerName.trim()
        require(trimmed.isNotEmpty()) { "成员展示名不能为空" }
        database.withTransaction {
            val target = requireNotNull(warMemberDao.getById(warMemberId)) {
                "参战记录不存在：$warMemberId"
            }
            val conflict = warMemberDao.getByEvent(target.eventId)
                .any { it.id != warMemberId && it.playerName == trimmed }
            if (conflict) {
                throw WarMemberNameConflictException(trimmed)
            }
            warMemberDao.updatePlayerNameAndRawName(warMemberId, trimmed, trimmed)
        }
    }

    /**
     * 身份纠正（PRD FR-1.10 / 4.6.3）：只改 `memberId` + `linkStatus`，
     * `rawName` / `playerName` / `rank` / 进攻数据一律不动；目标身份已在本场 ⇒
     * [MemberAlreadyInEventException]。同一方法把 `linkStatus` 改回 pending 即撤销。
     */
    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        database.withTransaction {
            val target = requireNotNull(warMemberDao.getById(warMemberId)) {
                "参战记录不存在：$warMemberId"
            }
            requireNotNull(memberDao.getById(targetMemberId)) {
                "目标成员身份不存在：$targetMemberId"
            }
            val alreadyLinked = warMemberDao.getByEvent(target.eventId)
                .any { it.id != warMemberId && it.memberId == targetMemberId }
            if (alreadyLinked) {
                throw MemberAlreadyInEventException(targetMemberId)
            }
            warMemberDao.updateMemberIdAndLinkStatus(warMemberId, targetMemberId, linkStatus.wireValue)
        }
    }

    /**
     * 撤销删除（PRD FR-2.3 / 4.8）：
     * 保留 `event.id` / `externalKey` / `name` / `type` / `round` / `isSample` / `createdAt`，
     * `importedAt` 记为本次恢复时刻；参战与进攻重新插入（内部自增 id 会变），
     * 汇总按 PRD 6.9 重算。`externalKey` 冲突（同一场已在库）⇒ [ImportCommitException]。
     */
    override suspend fun restoreEvent(detail: WarEventDetail) {
        database.withTransaction {
            if (warEventDao.getById(detail.event.id) != null) {
                throw ImportCommitException("战报已存在，不能重复恢复：${detail.event.id}")
            }
            if (warEventDao.getByExternalKey(detail.event.externalKey) != null) {
                throw ImportCommitException(
                    "externalKey 已存在，不能恢复：${detail.event.externalKey}",
                )
            }
            val restored = WarAggregateRules.recomputeSummary(
                detail.event.copy(importedAt = System.currentTimeMillis()),
                detail.members,
            )
            try {
                warEventDao.insert(WarEventMapper.toEntity(restored))
                detail.members.forEach { memberWithAttacks ->
                    val persistedWarMemberId = warMemberDao.insert(
                        WarMemberMapper.toEntity(
                            memberWithAttacks.warMember.copy(
                                id = WarMember.NO_ID,
                                eventId = restored.id,
                            ),
                        ),
                    )
                    memberWithAttacks.attacks.forEach { attack ->
                        attackDao.insert(
                            AttackMapper.toEntity(
                                attack.copy(id = Attack.NO_ID, warMemberId = persistedWarMemberId),
                            ),
                        )
                    }
                }
                // 撤销删除：把当初解绑的溯源图重新挂回这场战报（PRD FR-7.7）。
                // 批次 id 记在 event.sourceBatchId 上，长图文件一直没删，所以这里只需回填归属。
                restored.sourceBatchId?.let { batchId -> traceDao.bindEvent(batchId, restored.id) }
            } catch (exception: SQLiteConstraintException) {
                throw ImportCommitException("恢复战报失败，已整体回滚：${detail.event.id}", exception)
            }
        }
    }

    /** 单场完整快照：事件行 + `rank` 升序成员 + 各自进攻（PRD 6.5）。 */
    private suspend fun loadDetail(eventId: String): WarEventDetail? {
        val eventEntity = warEventDao.getById(eventId) ?: return null
        return EventDetailAssembler.assemble(
            eventEntity = eventEntity,
            memberEntities = warMemberDao.getByEvent(eventId),
            attackEntities = attackDao.getByEvent(eventId),
        )
    }

    /** PRD 6.9：成员/进攻变更后重算推导汇总，读与写用同一个函数，避免出现两个「总星数」。 */
    private suspend fun recomputeSummary(eventId: String) {
        val detail = loadDetail(eventId) ?: return
        val recomputed = WarAggregateRules.recomputeSummary(detail.event, detail.members)
        warEventDao.update(WarEventMapper.toEntity(recomputed))
    }
}
