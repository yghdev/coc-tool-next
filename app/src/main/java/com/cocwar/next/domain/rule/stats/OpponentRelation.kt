package com.cocwar.next.domain.rule.stats

/**
 * 进攻与本人排名的关系（PRD FR-3.3）：
 * - 越位：对手序号 < 本人 rank；
 * - 对位：对手序号 == 本人 rank，或未记录（null 按对位处理）；
 * - 下位：对手序号 > 本人 rank。
 */
enum class OpponentRelation {
    OUT_OF_POSITION,
    SAME_POSITION,
    DOWN_POSITION,
    ;

    companion object {
        fun of(ownRank: Int, opponentRank: Int?): OpponentRelation {
            require(ownRank >= 1) { "ownRank 必须 ≥ 1：$ownRank" }
            if (opponentRank == null) return SAME_POSITION
            require(opponentRank in 1..50) { "opponentRank 必须为 1..50：$opponentRank" }
            return when {
                opponentRank < ownRank -> OUT_OF_POSITION
                opponentRank == ownRank -> SAME_POSITION
                else -> DOWN_POSITION
            }
        }
    }
}
