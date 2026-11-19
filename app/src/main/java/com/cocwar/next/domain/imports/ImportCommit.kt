package com.cocwar.next.domain.imports

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 导入保存的输入契约（PRD FR-1.6 / 4.6.3）。
 *
 * 预览页把所有用户修正都折叠进本请求；Repository 在一个事务里完成
 * 「身份 → 在册 → 事件 → 参战 → 进攻 → 汇总重算」，任一步失败整体回滚。
 */
data class ImportCommitRequest(
    val type: WarType,
    /** 业务时间（归档月份依据，固定东八区）。 */
    val createdAt: Long,
    /**
     * 自定义战报名；null = 按 SAABBCC 自动取号
     * （部落战当月最大 + 1，联赛当月最小未用 1..7）。
     */
    val name: String? = null,
    val rows: List<ImportCommitRow>,
    /**
     * 截图批次 id（阶段3B）：从截屏通知进导入页并保存时带上，落库到 `war_events.source_batch_id`，
     * 用来回答「这批截图是不是已经导入过」。手工 CSV / 备份恢复 / 本机新建为 null。
     *
     * 一个批次最多对应一场战报（DB 层 UNIQUE 索引兜底）。
     */
    val sourceBatchId: String? = null,
) {
    init {
        require(createdAt > 0L) { "createdAt 必须是正数毫秒时间戳" }
        require(rows.isNotEmpty()) { "导入至少需要一行成员" }
        require(rows.map { it.rank }.distinct().size == rows.size) {
            "同一场 rank 必须唯一"
        }
        require(rows.map { it.playerName }.distinct().size == rows.size) {
            "同一场 playerName 必须唯一（消歧应已在预览层完成）"
        }
        require(name == null || name.isNotBlank()) { "自定义战报名不能为空串" }
        require(sourceBatchId == null || sourceBatchId.isNotBlank()) { "截图批次 id 不能为空串" }
    }
}

/** 一行成员的最终提交数据。 */
data class ImportCommitRow(
    val rank: Int,
    /** 原始名字，一字不改。 */
    val rawName: String,
    /** 消歧后的本场展示名；同场唯一。 */
    val playerName: String,
    /** 职位快照；新入册成员的职位也由此决定（默认 member）。 */
    val roleSnapshot: Role,
    /** 有效贡献星数；`-1` 必须已在预览层归 0（库内永不出现 -1）。 */
    val totalStars: Int,
    val linkStatus: LinkStatus,
    val identity: ImportIdentityChoice,
    val attacks: List<ImportAttackInput>,
) {
    init {
        require(rank >= 1) { "rank 必须 ≥ 1：$rank" }
        require(rawName.isNotBlank()) { "rawName 不能为空" }
        require(playerName.isNotBlank()) { "playerName 不能为空" }
        require(totalStars >= 0) { "totalStars 不能为负（-1 应在预览层归零）：$totalStars" }
        require(attacks.map { it.order }.distinct().size == attacks.size) {
            "同一成员进攻 order 必须唯一"
        }
    }
}

/** 身份归属：复用已有 Member，或新建 Member。 */
sealed interface ImportIdentityChoice {
    data class Existing(val memberId: Long) : ImportIdentityChoice {
        init {
            require(memberId > 0L) { "memberId 必须 > 0：$memberId" }
        }
    }

    data class New(val canonicalName: String) : ImportIdentityChoice {
        init {
            require(canonicalName.isNotBlank()) { "新成员 canonicalName 不能为空" }
        }
    }
}

/** 一次进攻的最终提交数据（`-1` 已归零、未记录已丢弃）。 */
data class ImportAttackInput(
    val order: Int,
    val destruction: Int,
    val opponentRank: Int?,
    val rawStars: Int? = null,
) {
    init {
        require(order in 1..2) { "进攻序号必须为 1..2：$order" }
        require(destruction in 0..100) { "摧毁率必须为 0..100：$destruction" }
        require(opponentRank == null || opponentRank in 1..50) {
            "对手序号必须为 1..50 或 null：$opponentRank"
        }
        require(rawStars == null || rawStars in 0..3) { "原始星数必须为 0..3 或 null：$rawStars" }
    }
}

/** 保存结果（预览页据此跳转详情/列表）。 */
data class ImportCommitResult(
    val eventId: String,
    val eventName: String,
    /** 本次新建的 Member 数量（用于提示「已入册 N 人」）。 */
    val newMemberCount: Int,
)
