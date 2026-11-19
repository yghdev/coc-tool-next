package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitResult
import com.cocwar.next.domain.imports.ImportCommitRow
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.DuplicateSourceBatchException
import com.cocwar.next.domain.repository.ImportCommitException
import com.cocwar.next.domain.repository.LeagueMonthFullException
import com.cocwar.next.domain.repository.MemberNameConflictException
import com.cocwar.next.domain.repository.WarEventValidationException
import com.cocwar.next.domain.repository.WarImportRepository
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.roster.RosterSortOrder
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.scope.YearMonth
import com.cocwar.next.domain.rule.war.WarAggregateRules
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 导入保存实现（PRD FR-1.6 / 4.3 / 4.3.1 / 4.6.3 / 6.9 / 8.2）。
 *
 * 与 [WarEventRepositoryImpl.saveWarEvent] 的区别：导入路径要在**同一个事务**里
 * 新建 `Member` 身份与 `RosterEntry`，顺序固定为
 * 「联赛场次校验 → 命名/取号 → 身份 → 在册 → 聚合校验 → 事件 → 参战 → 进攻 → 汇总」。
 *
 * 任何一步失败整体回滚；数据库约束失败（触发器 / 唯一索引 / 外键）统一翻译成
 * [ImportCommitException]，不把 SQL 异常泄露给上层，也不吞掉领域异常。
 */
@Singleton
class WarImportRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val warEventDao: WarEventDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
) : WarImportRepository {

    override suspend fun commitImport(request: ImportCommitRequest): ImportCommitResult =
        try {
            database.withTransaction { commitInTransaction(request) }
        } catch (exception: SQLiteConstraintException) {
            // PRD FR-1.6 / 阶段3B：数据库约束失败也必须整体回滚，不留半场数据；
            // 批次唯一索引冲突要翻译成「这批截图已经导入过」，而不是把 SQL 异常丢给用户。
            throw translateConstraintFailure(request, exception)
        }

    /**
     * 约束失败 → 领域异常（事务已由 `withTransaction` 整体回滚，不留半场数据）。
     *
     * 阶段3B：先按批次回查。批次已落库 ⇒ 就是「同一个批次重复导入」，
     * 让界面说清是第 N 场已经导入过；否则保持原来的 [ImportCommitException] 语义
     * （其它约束冲突不猜原因，也不把 SQL 异常丢给用户）。
     */
    private suspend fun translateConstraintFailure(
        request: ImportCommitRequest,
        cause: SQLiteConstraintException,
    ): Nothing {
        val batchId = request.sourceBatchId
        val existing = batchId?.let { warEventDao.getBySourceBatchId(it) }
        if (existing != null) {
            throw DuplicateSourceBatchException(existing.name, ordinalOf(batchId))
        }
        throw ImportCommitException("导入保存失败，已整体回滚", cause)
    }

    /** 该批次已落库那场的「第 N 场」（口径见 [ImportedBatchOrdinals]）；算不出来返回 null。 */
    private suspend fun ordinalOf(batchId: String): Int? =
        ImportedBatchOrdinals.compute(warEventDao.getAllAscending())[batchId]

    /** PRD FR-1.6：保存前预检「该自然月已有几场联赛」（同月最多 7 场，PRD 4.3.1）。 */
    override suspend fun countLeagueEventsInMonth(createdAt: Long): Int {
        require(createdAt > 0L) { "createdAt 必须是正数毫秒时间戳：$createdAt" }
        val range = MonthWindow.rangeOf(createdAt)
        return warEventDao.countByTypeAndRange(
            type = WarType.LEAGUE.wireValue,
            startInclusive = range.startInclusiveMillis,
            endExclusive = range.endExclusiveMillis,
        )
    }

    private suspend fun commitInTransaction(request: ImportCommitRequest): ImportCommitResult {
        val yearMonth = MonthWindow.yearMonthOf(request.createdAt)
        val monthRange = MonthWindow.range(yearMonth.year, yearMonth.month)
        val existingInMonth = warEventDao.getInRange(
            startInclusive = monthRange.startInclusiveMillis,
            endExclusive = monthRange.endExclusiveMillis,
        )

        ensureLeagueMonthHasRoom(request.type, existingInMonth, yearMonth)
        val round = resolveRound(request.type, existingInMonth, yearMonth)
        val name = resolveName(request, existingInMonth, yearMonth, round)

        // 业务时间与录入时刻分开：createdAt 决定归月（PRD 6.10），importedAt 仅诊断（PRD 4.2.1）。
        val now = System.currentTimeMillis()
        val event = WarEvent.createLocal(
            name = name,
            type = request.type,
            round = round,
            createdAt = request.createdAt,
            importedAt = now,
            sourceBatchId = request.sourceBatchId,
        )

        val resolution = resolveIdentities(request.rows, now)
        ensureRosterEntries(request.rows, resolution.memberIds, now)
        val warMembers = buildWarMembers(event, request.rows, resolution.memberIds)

        // PRD FR-1.6：聚合校验（rank / playerName / 同一身份重复 / 槽位）有 error 一律拒绝。
        val errors = WarAggregateRules.validate(event, warMembers).filter { it.isError }
        if (errors.isNotEmpty()) {
            throw WarEventValidationException(errors)
        }

        // PRD 6.9：汇总由同一纯函数产出后随事件一起写入，不再二次 UPDATE。
        val summary = WarAggregateRules.recomputeSummary(event, warMembers)
        warEventDao.insert(WarEventMapper.toEntity(summary))

        warMembers.forEach { memberWithAttacks ->
            val persistedWarMemberId = warMemberDao.insert(
                WarMemberMapper.toEntity(memberWithAttacks.warMember),
            )
            memberWithAttacks.attacks.forEach { attack ->
                attackDao.insert(AttackMapper.toEntity(attack.copy(warMemberId = persistedWarMemberId)))
            }
        }

        return ImportCommitResult(
            eventId = event.id,
            eventName = name,
            newMemberCount = resolution.newMemberCount,
        )
    }

    /** PRD 4.3.1 / FR-1.6：同月联赛已满 7 场直接拒绝，本地数据不动。 */
    private fun ensureLeagueMonthHasRoom(
        type: WarType,
        existingInMonth: List<WarEventEntity>,
        yearMonth: YearMonth,
    ) {
        if (type != WarType.LEAGUE) return
        val leagueCount = existingInMonth.count { it.type == WarType.LEAGUE.wireValue }
        if (!WarAggregateRules.canAppendLeagueRound(leagueCount)) {
            throw LeagueMonthFullException(yearMonth.year, yearMonth.month)
        }
    }

    /** 联赛取当月最小未用场次 1..7；部落战恒为 0（PRD 4.2.1 / 4.3）。 */
    private fun resolveRound(
        type: WarType,
        existingInMonth: List<WarEventEntity>,
        yearMonth: YearMonth,
    ): Int = when (type) {
        WarType.WAR -> 0
        WarType.LEAGUE -> WarNaming.nextLeagueRound(
            existingInMonth.map { it.name },
            yearMonth.year,
            yearMonth.month,
        ) ?: throw ImportCommitException(
            "${yearMonth.year}年${yearMonth.month}月联赛场次序号已用尽（1..7），无法自动取号",
        )
    }

    /** PRD 4.3：自定义名原样使用；否则按 SAABBCC 取号生成（war 最大 +1 / league 用 round）。 */
    private fun resolveName(
        request: ImportCommitRequest,
        existingInMonth: List<WarEventEntity>,
        yearMonth: YearMonth,
        round: Int,
    ): String {
        request.name?.let { return it }
        val sequence = when (request.type) {
            WarType.WAR -> {
                val next = WarNaming.nextWarSequence(
                    existingInMonth.map { it.name },
                    yearMonth.year,
                    yearMonth.month,
                )
                if (next > WarNaming.WAR_MAX_SEQUENCE) {
                    throw ImportCommitException(
                        "${yearMonth.year}年${yearMonth.month}月部落战序号已用尽（CC 最大 99）",
                    )
                }
                next
            }
            WarType.LEAGUE -> round
        }
        return WarNaming.format(yearMonth.year, yearMonth.month, sequence, request.type)
    }

    /**
     * PRD 4.6.3 / FR-1.6：为每行确定 `memberId`。
     *
     * - `Existing`：身份必须存在，否则整体拒绝（不能留下指向空身份的参战记录）；
     * - `New`：`canonicalName` 必须全局唯一，冲突抛 [MemberNameConflictException]；
     *   插入时 `Member.key` 用新 UUID（身份稳定键，PRD 4.2.2）。
     */
    private suspend fun resolveIdentities(
        rows: List<ImportCommitRow>,
        now: Long,
    ): IdentityResolution {
        var newMemberCount = 0
        val memberIds = ArrayList<Long>(rows.size)
        rows.forEach { row ->
            when (val choice = row.identity) {
                is ImportIdentityChoice.Existing -> {
                    if (memberDao.getById(choice.memberId) == null) {
                        throw ImportCommitException("导入引用的成员身份不存在：memberId=${choice.memberId}")
                    }
                    memberIds += choice.memberId
                }
                is ImportIdentityChoice.New -> {
                    if (memberDao.findByCanonicalName(choice.canonicalName) != null) {
                        throw MemberNameConflictException(choice.canonicalName)
                    }
                    val newId = memberDao.insert(
                        MemberEntity(
                            key = UUID.randomUUID().toString(),
                            canonicalName = choice.canonicalName,
                            createdAt = now,
                        ),
                    )
                    memberIds += newId
                    newMemberCount++
                }
            }
        }
        return IdentityResolution(memberIds = memberIds, newMemberCount = newMemberCount)
    }

    /**
     * PRD 4.2.6 / FR-1.6：名单外的身份写入在册记录。
     *
     * `sortOrder` 用间隔 1024 递增（同一事务内连续分配，不重排全表）；
     * `joinedAt = now`；职位取该行的 `roleSnapshot`。
     * **已在册的成员一律不动**职位/入册时间/顺序（导入不能覆盖用户维护的花名册）。
     */
    private suspend fun ensureRosterEntries(
        rows: List<ImportCommitRow>,
        memberIds: List<Long>,
        now: Long,
    ) {
        var currentMaxSortOrder = rosterDao.maxSortOrder()
        rows.forEachIndexed { index, row ->
            val memberId = memberIds[index]
            if (rosterDao.getEntry(memberId) != null) return@forEachIndexed
            val sortOrder = RosterSortOrder.next(currentMaxSortOrder)
            rosterDao.insert(
                RosterEntryEntity(
                    memberId = memberId,
                    role = row.roleSnapshot.wireValue,
                    joinedAt = now,
                    sortOrder = sortOrder,
                ),
            )
            currentMaxSortOrder = sortOrder
        }
    }

    /** 组装写模型：进攻的 `warMemberId` 只是占位，落库时用刚插入的参战记录 id 覆盖。 */
    private fun buildWarMembers(
        event: WarEvent,
        rows: List<ImportCommitRow>,
        memberIds: List<Long>,
    ): List<WarMemberWithAttacks> = rows.mapIndexed { index, row ->
        WarMemberWithAttacks(
            warMember = WarMember(
                eventId = event.id,
                memberId = memberIds[index],
                rawName = row.rawName,
                playerName = row.playerName,
                rank = row.rank,
                roleSnapshot = row.roleSnapshot,
                totalStars = row.totalStars,
                linkStatus = row.linkStatus,
            ),
            attacks = row.attacks.map { input ->
                Attack(
                    warMemberId = PLACEHOLDER_WAR_MEMBER_ID,
                    order = input.order,
                    destruction = input.destruction,
                    opponentRank = input.opponentRank,
                    rawStars = input.rawStars,
                )
            },
        )
    }

    /** 身份解析结果：与 `request.rows` 逐行对齐的 memberId + 新建身份数。 */
    private data class IdentityResolution(
        val memberIds: List<Long>,
        val newMemberCount: Int,
    )

    private companion object {
        /**
         * 写路径占位值：`Attack.warMemberId` 在 Domain 里必须 > 0（读路径约束），
         * 但真实 id 只有插入参战记录后才知道；Repository 插入进攻时会覆盖它。
         */
        const val PLACEHOLDER_WAR_MEMBER_ID: Long = Long.MAX_VALUE
    }
}
