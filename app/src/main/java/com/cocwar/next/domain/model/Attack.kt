package com.cocwar.next.domain.model

/**
 * 一次进攻（PRD 4.2.4）。
 *
 * - [destruction] 是摧毁率；`0` 表示空刀占位，不是「未知」。
 * - [opponentRank] 为 null 表示「未记录」，统计时按「对位」处理。
 * - [rawStars] 是本次进攻的原始星数，只用于展示与校验，**不参与任何求和**。
 *   成员星数一律用 [WarMember.totalStars]（有效贡献）。
 */
data class Attack(
    /** 0 表示尚未落库。 */
    val id: Long = NO_ID,
    val warMemberId: Long,
    /** 第几次进攻：部落战 1..2，联赛 1；同一成员内唯一。 */
    val order: Int,
    val destruction: Int,
    val opponentRank: Int? = null,
    val rawStars: Int? = null,
) {
    init {
        require(id >= NO_ID) { "Attack.id 不能为负：$id" }
        require(warMemberId > 0L) { "Attack.warMemberId 必须指向已存在的参战记录：$warMemberId" }
        require(order in 1..2) { "Attack.order 必须为 1..2：$order" }
        require(destruction in 0..100) { "Attack.destruction 必须为 0..100：$destruction" }
        require(opponentRank == null || opponentRank in 1..50) {
            "Attack.opponentRank 必须为 1..50 或 null：$opponentRank"
        }
        require(rawStars == null || rawStars in 0..3) {
            "Attack.rawStars 必须为 0..3 或 null：$rawStars"
        }
    }

    val isPersisted: Boolean get() = id != NO_ID

    companion object {
        const val NO_ID: Long = 0L
    }
}
