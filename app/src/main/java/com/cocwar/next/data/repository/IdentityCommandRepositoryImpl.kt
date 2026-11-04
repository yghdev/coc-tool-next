package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.MemberOperationDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.MemberOperationMapper
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.IdentityOperationType
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MergeResult
import com.cocwar.next.domain.identity.PendingCorrectionResult
import com.cocwar.next.domain.identity.RenameResult
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.repository.IdentityCommandRepository
import com.cocwar.next.domain.repository.MemberIdentityNotFoundException
import com.cocwar.next.domain.repository.MemberMergeConflictException
import com.cocwar.next.domain.repository.MemberNameOccupiedException
import com.cocwar.next.domain.repository.RosterChoiceRequiredException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 成员身份写路径实现（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 每个方法都在**一个事务**里完成「改身份 + 迁移参战记录 + 在册归属 + 写操作记录」，
 * 任一步失败整体回滚，不允许出现「战报改挂了一半、在册没改」的中间态。
 *
 * 自动备份不属于仓储职责：调用方（ViewModel / use case）必须先调
 * `BackupRepository.autoBackupBeforeDangerousOperation()`，失败即中止（FR-8.8）。
 */
@Singleton
class IdentityCommandRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
    private val warMemberDao: WarMemberDao,
    private val memberOperationDao: MemberOperationDao,
) : IdentityCommandRepository {

    /**
     * 全局改名（FR-6.6）：只改 `Member.canonicalName`；历史 `WarMember.rawName` / `playerName`
     * 一律不动（那是当时的记录）。名字被其他身份占用 ⇒ [MemberNameOccupiedException]。
     *
     * 与旧名相同视为幂等：直接返回当前身份，**不写操作记录**。
     */
    override suspend fun renameMember(memberId: Long, newName: String, now: Long): RenameResult =
        database.withTransaction {
            require(now > 0L) { "now 必须是正数毫秒时间戳：$now" }
            val member = memberDao.getById(memberId)
                ?: throw MemberIdentityNotFoundException(memberId)
            val trimmed = newName.trim()
            require(trimmed.isNotEmpty()) { "成员名字不能为空" }
            if (trimmed == member.canonicalName) {
                return@withTransaction RenameResult(MemberMapper.toDomain(member))
            }
            memberDao.findByCanonicalName(trimmed)?.let { occupied ->
                if (occupied.id != memberId) throw MemberNameOccupiedException(trimmed)
            }
            try {
                memberDao.updateCanonicalName(memberId, trimmed)
            } catch (exception: SQLiteConstraintException) {
                // 唯一索引兜底（并发/预检查漏网）：事务回滚，翻译成领域异常。
                throw MemberNameOccupiedException(trimmed)
            }
            val affectedWarRecords = warMemberDao.countByMemberId(memberId)
            insertOperation(
                type = IdentityOperationType.RENAME,
                sourceMemberId = memberId,
                sourceName = member.canonicalName,
                targetMemberId = memberId,
                targetName = trimmed,
                affectedWarRecords = affectedWarRecords,
                now = now,
            )
            RenameResult(MemberMapper.toDomain(member.copy(canonicalName = trimmed)))
        }

    /**
     * 全局合并 A → B（FR-6.7），单事务：
     * 1. 同场冲突检测（A、B 同时出现在某场）⇒ 拒绝，数据一字不动；
     * 2. 在册归属：都在册必须显式选择（[keepRosterOf]），joinedAt 取较早者；
     *    只有 source 在册则把该条迁到 target；只有 target / 都不在册不动；
     * 3. source 的参战记录全部改挂 target；
     * 4. 删除 source `Member`；
     * 5. 写 `merge` 操作记录。
     */
    override suspend fun mergeMembers(
        sourceMemberId: Long,
        targetMemberId: Long,
        keepRosterOf: KeepRoster?,
        now: Long,
    ): MergeResult = database.withTransaction {
        require(now > 0L) { "now 必须是正数毫秒时间戳：$now" }
        if (sourceMemberId == targetMemberId) {
            throw IllegalArgumentException("不能把成员身份合并到自己：memberId=$sourceMemberId")
        }
        val source = memberDao.getById(sourceMemberId)
            ?: throw MemberIdentityNotFoundException(sourceMemberId)
        val target = memberDao.getById(targetMemberId)
            ?: throw MemberIdentityNotFoundException(targetMemberId)

        val coOccurringNames = warMemberDao.getCoOccurringEventNames(sourceMemberId, targetMemberId)
        if (coOccurringNames.isNotEmpty()) {
            throw MemberMergeConflictException(coOccurringNames)
        }

        val sourceEntry = rosterDao.getEntry(sourceMemberId)
        val targetEntry = rosterDao.getEntry(targetMemberId)
        if (sourceEntry != null && targetEntry != null) {
            val kept = keepRosterOf ?: throw RosterChoiceRequiredException()
            val keptEntry = if (kept == KeepRoster.SOURCE) sourceEntry else targetEntry
            val earliestJoinedAt = earlierJoinedAt(sourceEntry.joinedAt, targetEntry.joinedAt)
            // 先删 source 在册记录释放其 sortOrder，再改 target：避免 sort_order 唯一索引冲突。
            rosterDao.deleteEntry(sourceMemberId)
            rosterDao.update(
                targetEntry.copy(
                    role = keptEntry.role,
                    joinedAt = earliestJoinedAt,
                    sortOrder = keptEntry.sortOrder,
                ),
            )
        } else if (sourceEntry != null) {
            // 只有 source 在册：把在册记录迁到 target（先删后插，保持原 role/joinedAt/sortOrder）。
            rosterDao.deleteEntry(sourceMemberId)
            rosterDao.insert(
                RosterEntryEntity(
                    memberId = targetMemberId,
                    role = sourceEntry.role,
                    joinedAt = sourceEntry.joinedAt,
                    sortOrder = sourceEntry.sortOrder,
                ),
            )
        }

        // 参战记录改挂 target（同场冲突已在上面拦截，唯一索引只是兜底）。
        val transferredWarRecords = warMemberDao.moveWarMembersToTarget(sourceMemberId, targetMemberId)
        // source 已被清空在册与参战引用，可以删除身份；Member 历史由此并入 target。
        memberDao.deleteById(sourceMemberId)

        insertOperation(
            type = IdentityOperationType.MERGE,
            sourceMemberId = sourceMemberId,
            sourceName = source.canonicalName,
            targetMemberId = targetMemberId,
            targetName = target.canonicalName,
            affectedWarRecords = transferredWarRecords,
            now = now,
        )
        MergeResult(target = MemberMapper.toDomain(target), transferredWarRecords = transferredWarRecords)
    }

    /**
     * 批量纠正待确认身份（FR-6.10）：逐条校验 `pending`，目标已在该场的记录跳过并计数。
     *
     * 空 ids 是合法 no-op（返回 0/0，不写操作记录）；目标不存在抛领域异常。
     * 非 pending 记录属于失效输入 ⇒ 抛 `IllegalStateException` 并整体回滚。
     */
    override suspend fun correctPendingIdentities(
        warMemberIds: List<Long>,
        targetMemberId: Long,
        now: Long,
    ): PendingCorrectionResult = database.withTransaction {
        require(now > 0L) { "now 必须是正数毫秒时间戳：$now" }
        if (warMemberIds.isEmpty()) {
            return@withTransaction PendingCorrectionResult(correctedCount = 0, skippedCount = 0)
        }
        val target = memberDao.getById(targetMemberId)
            ?: throw MemberIdentityNotFoundException(targetMemberId)

        var changedCount = 0
        var skippedCount = 0
        warMemberIds.forEach { warMemberId ->
            val warMember = warMemberDao.getById(warMemberId)
                ?: throw NoSuchElementException("参战记录不存在：warMemberId=$warMemberId")
            check(warMember.linkStatus == LinkStatus.PENDING.wireValue) {
                "参战记录不是待确认状态：warMemberId=$warMemberId（linkStatus=${warMember.linkStatus}）"
            }
            val targetAlreadyInEvent = warMemberDao.getByEvent(warMember.eventId)
                .any { it.id != warMemberId && it.memberId == targetMemberId }
            if (targetAlreadyInEvent) {
                // 目标身份已经在这场里：不能重复关联，跳过并计数（FR-6.10）。
                skippedCount++
            } else {
                warMemberDao.updateMemberIdAndLinkStatus(
                    warMemberId = warMemberId,
                    memberId = targetMemberId,
                    linkStatus = LinkStatus.CONFIRMED.wireValue,
                )
                changedCount++
            }
        }

        if (changedCount > 0) {
            insertOperation(
                type = IdentityOperationType.BATCH_CORRECT,
                sourceMemberId = null,
                sourceName = BATCH_CORRECT_SOURCE_NAME,
                targetMemberId = targetMemberId,
                targetName = target.canonicalName,
                affectedWarRecords = changedCount,
                now = now,
            )
        }
        PendingCorrectionResult(correctedCount = changedCount, skippedCount = skippedCount)
    }

    private suspend fun insertOperation(
        type: IdentityOperationType,
        sourceMemberId: Long?,
        sourceName: String,
        targetMemberId: Long?,
        targetName: String,
        affectedWarRecords: Int,
        now: Long,
    ) {
        memberOperationDao.insert(
            MemberOperationMapper.toEntity(
                IdentityOperation(
                    type = type,
                    sourceMemberId = sourceMemberId,
                    sourceName = sourceName,
                    targetMemberId = targetMemberId,
                    targetName = targetName,
                    affectedWarRecords = affectedWarRecords,
                    createdAt = now,
                ),
            ),
        )
    }

    /** joinedAt 取较早者；null 表示未知，不参与比较（两者都 null ⇒ null，不猜）。 */
    private fun earlierJoinedAt(first: Long?, second: Long?): Long? = when {
        first == null -> second
        second == null -> first
        else -> minOf(first, second)
    }

    private companion object {
        /** 批量纠正的操作记录里没有单一 source 身份，用固定文案占位（FR-6.10 只读历史）。 */
        const val BATCH_CORRECT_SOURCE_NAME: String = "批量纠正"
    }
}
