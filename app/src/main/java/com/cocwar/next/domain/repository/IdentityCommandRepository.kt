package com.cocwar.next.domain.repository

import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MergeResult
import com.cocwar.next.domain.identity.PendingCorrectionResult
import com.cocwar.next.domain.identity.RenameResult

/**
 * 成员身份写路径（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 每个方法**单事务**：改身份 + 迁移参战记录 + 在册归属 + 写操作记录，失败整体回滚。
 * 自动备份不属于仓储职责：调用方（ViewModel/use case）必须先调
 * `BackupRepository.autoBackupBeforeDangerousOperation()`，失败即中止（FR-8.8）。
 */
interface IdentityCommandRepository {

    /** 全局改名：只改 `Member.canonicalName`，历史 rawName/playerName 不动（FR-6.6）。 */
    suspend fun renameMember(memberId: Long, newName: String, now: Long): RenameResult

    /**
     * 全局合并 A → B（FR-6.7）：
     * 1. A 的 WarMember.memberId 改为 B；
     * 2. 在册归属按 [keepRosterOf] 处理；两者都在册时由用户显式选择，joinedAt 取较早者；
     * 3. 删除 A 的 Member；
     * 4. 写操作记录。
     */
    suspend fun mergeMembers(
        sourceMemberId: Long,
        targetMemberId: Long,
        keepRosterOf: KeepRoster?,
        now: Long,
    ): MergeResult

    /** 批量纠正待确认记录到同一目标身份（FR-6.10）；目标已在该场的记录跳过并计数。 */
    suspend fun correctPendingIdentities(
        warMemberIds: List<Long>,
        targetMemberId: Long,
        now: Long,
    ): PendingCorrectionResult
}

/** 改名目标名已被其他 Member 占用（唯一索引冲突）；事务已回滚。 */
class MemberNameOccupiedException(val name: String) :
    IllegalStateException("成员名字「$name」已被其他身份占用，请改用合并")

/** 合并被同场冲突阻止（A、B 同时出现在某场）。 */
class MemberMergeConflictException(val eventNames: List<String>) :
    IllegalStateException("两个身份同时出现在同一场战报中，不能合并：${eventNames.joinToString()}")

/** 合并需要显式选择保留哪条在册记录，但调用方没有提供。 */
class RosterChoiceRequiredException :
    IllegalStateException("两个身份都在册，必须选择保留哪条在册记录")

/** 身份不存在（已被删除/输入失效）。 */
class MemberIdentityNotFoundException(val memberId: Long) :
    IllegalStateException("成员身份不存在：$memberId")
