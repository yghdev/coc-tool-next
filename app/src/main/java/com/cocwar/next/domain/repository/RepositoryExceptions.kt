package com.cocwar.next.domain.repository

import com.cocwar.next.domain.rule.war.WarAggregateRules

/** 战报保存前的聚合校验失败；[violations] 中 `isError = true` 的条目为阻断原因。 */
class WarEventValidationException(
    val violations: List<WarAggregateRules.Violation>,
) : IllegalArgumentException(
    violations.joinToString("；") { it.message },
)

/** `externalKey` 已存在：同一场战报不能重复创建（备份幂等由调用方按 事件ID 判断）。 */
class DuplicateWarEventException(val externalKey: String) :
    IllegalStateException("externalKey 已存在：$externalKey")

/** 该自然月联赛已满 7 场（PRD 4.3.1 / FR-1.6）：拒绝保存，本地数据不动。 */
class LeagueMonthFullException(val year: Int, val month: Int) :
    IllegalStateException("${year}年${month}月联赛已满 7 场，请检查是否重复导入")

/** 本场改名撞到已存在的展示名（PRD FR-3.3 / RL-2）：直接拒绝，不自动加编号、不合并。 */
class WarMemberNameConflictException(val conflictName: String) :
    IllegalArgumentException("本场已有同名成员「$conflictName」，改名会造成重名")

/** 目标成员身份已经出现在同一场里（一个真实成员不可能一场出现两次）。 */
class MemberAlreadyInEventException(val memberId: Long) :
    IllegalArgumentException("该成员身份已经在本场中，不能重复关联（memberId=$memberId）")

/** 导入事务中的其他冲突/约束失败；保证整体回滚，不留半场数据（PRD FR-1.6）。 */
class ImportCommitException(message: String, cause: Throwable? = null) :
    IllegalStateException(message, cause)

/**
 * 同一个截图批次重复落库（阶段3B）：一个批次最多对应一场战报。
 *
 * 由 `war_events.source_batch_id` 的 UNIQUE 索引冲突翻译而来，事务已整体回滚；
 * [ordinal] 是已落库那场的「第 N 场」（口径见 `WarEventRepository.importedBatches`），
 * 取不到时为 null，界面改用战报名 [eventName] 兜底。
 */
class DuplicateSourceBatchException(
    val eventName: String,
    val ordinal: Int?,
) : IllegalStateException("截图批次已导入过：$eventName")

/** 导入时新成员的 canonicalName 与已存在身份冲突：拒绝并提示改名/合并（PRD 4.2.2 / FR-6.6）。 */
class MemberNameConflictException(val canonicalName: String) :
    IllegalStateException("成员名「$canonicalName」已被其他身份占用，请改名或使用合并")
