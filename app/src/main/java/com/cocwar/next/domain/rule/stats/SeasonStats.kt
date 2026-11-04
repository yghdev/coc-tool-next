package com.cocwar.next.domain.rule.stats

/**
 * 联赛赛季读模型（FR-5 / PRD 6.6）。
 *
 * 范围 = 某年某月的全部联赛场次（1~7 场，可能不足 7 场）；
 * 归档月份只看 createdAt 的东八区自然月，不存在赛季窗口/开始日推算（PRD 4.3.1 / 6.10）。
 */
data class SeasonHeroStats(
    val recordedRounds: Int,
    val totalStars: Int,
    /** 各场「参战人数 × 3」之和。 */
    val maxStarsSum: Int,
    /** 星数完成 = 实际总星数 ÷ 理论最大星；零分母为 0。 */
    val starCompletion: Double,
    val fullRoundCount: Int,
    /** 满场率分母是已录像场次数，不是固定 7。 */
    val fullRoundRate: Double,
) {
    init {
        require(recordedRounds >= 0)
        require(totalStars >= 0 && maxStarsSum >= 0)
        require(fullRoundCount in 0..recordedRounds)
        require(starCompletion in 0.0..1.0) { "星数完成必须在 0..1：$starCompletion" }
        require(fullRoundRate in 0.0..1.0) { "满场率必须在 0..1：$fullRoundRate" }
    }
}

/** 场次总览（FR-5.3）：按 round 升序，只展示已录像场次。 */
data class SeasonRoundStats(
    val eventId: String,
    val eventName: String,
    val round: Int,
    val createdAt: Long,
    val memberCount: Int,
    val attackedMemberCount: Int,
    val totalStars: Int,
    val maxStars: Int,
    val isFull: Boolean,
) {
    init {
        require(eventId.isNotBlank())
        require(round in 1..7) { "联赛场次必须在 1..7：$round" }
        require(memberCount >= 0 && attackedMemberCount in 0..memberCount)
        require(totalStars >= 0 && maxStars >= 0)
    }
}

/**
 * 成员出战轮换（FR-5.4）：
 * - 出战场次 = 该 Member 出现过的场次数；
 * - 出刀场次 = 其中有任意一次 destruction > 0 的场次数；
 * - 缺阵 = 已录像场次数 − 出战场次（累计，不要求连续；负数取 0）。
 * 已离队成员也保留（赛季是历史回顾），用 [inRoster] 标记。
 */
data class SeasonMemberStats(
    val memberId: Long,
    val displayName: String,
    val inRoster: Boolean,
    val appearedRounds: Int,
    val attackedRounds: Int,
    val absentRounds: Int,
    val totalStars: Int,
    val threeStarCount: Int,
) {
    init {
        require(memberId > 0L)
        require(displayName.isNotBlank())
        require(appearedRounds >= 0 && attackedRounds in 0..appearedRounds)
        require(absentRounds >= 0)
        require(totalStars >= 0 && threeStarCount >= 0)
    }
}

/** 赛季视图一次性数据包。 */
data class SeasonStatsData(
    val year: Int,
    val month: Int,
    val hero: SeasonHeroStats,
    val rounds: List<SeasonRoundStats>,
    val members: List<SeasonMemberStats>,
) {
    init {
        require(month in 1..12)
        require(rounds.map { it.round }.distinct().size == rounds.size) {
            "同一赛季内 round 不能重复"
        }
        require(rounds == rounds.sortedBy { it.round }) { "场次必须按 round 升序" }
    }

    val isEmpty: Boolean get() = rounds.isEmpty()
}
