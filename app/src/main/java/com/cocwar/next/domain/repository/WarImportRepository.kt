package com.cocwar.next.domain.repository

import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitResult

/**
 * 导入保存入口（PRD FR-1.6）。
 *
 * 与普通 [WarEventRepository.saveWarEvent] 的区别：本接口允许在同一事务里
 * **新建 Member 身份与 RosterEntry**，这是导入路径特有的原子写：
 * 身份 → 在册 → 事件 → 参战 → 进攻 → 汇总重算。
 */
interface WarImportRepository {

    /**
     * 原子保存一次导入。
     *
     * 失败语义：
     * - 校验失败 → [WarEventValidationException]；
     * - 该自然月联赛已满 7 场 → [LeagueMonthFullException]；
     * - 新成员 canonicalName 与既有身份冲突 → [MemberNameConflictException]；
     * - 该截图批次已导入过（`source_batch_id` UNIQUE 冲突）→ [DuplicateSourceBatchException]；
     * - 其他数据库约束失败 → [ImportCommitException]（整体回滚，不留半场数据）。
     */
    suspend fun commitImport(request: ImportCommitRequest): ImportCommitResult

    /** 指定业务时间所在东八区自然月里，已有的联赛场次数（保存前预检用，PRD FR-1.6）。 */
    suspend fun countLeagueEventsInMonth(createdAt: Long): Int
}
