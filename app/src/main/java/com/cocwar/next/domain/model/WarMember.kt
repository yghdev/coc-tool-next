package com.cocwar.next.domain.model

/**
 * 某场战报里的一名参战成员（PRD 4.2.3）。
 *
 * 三种名字必须分清：
 * - [rawName]：截图/CSV 里的原始名字，一字不改；
 * - [playerName]：同场消歧后的展示名（如 `余味2`），同场唯一；
 * - 关联到谁由 [memberId] 决定，编号后缀不参与身份判定。
 *
 * [rank] 同时承担「游戏显示排名」与「截图行序」两种职责，非空且同场唯一。
 * [totalStars] 是**有效贡献星数**（游戏显示值），不是逐次进攻星数之和。
 */
data class WarMember(
    /** 0 表示尚未落库。 */
    val id: Long = NO_ID,
    val eventId: String,
    val memberId: Long,
    val rawName: String,
    val playerName: String,
    /** 游戏战报里的显示排名，即截图行序；≥ 1 且同场唯一。 */
    val rank: Int,
    /** 当场的职位快照；展示时以在册职位覆盖（PRD 4.4）。 */
    val roleSnapshot: Role,
    /** 该成员本场的有效贡献星数（PRD 4.7）。 */
    val totalStars: Int,
    val linkStatus: LinkStatus = LinkStatus.CONFIRMED,
) {
    init {
        require(id >= NO_ID) { "WarMember.id 不能为负：$id" }
        require(eventId.isNotBlank()) { "WarMember.eventId 不能为空" }
        require(memberId > 0L) { "WarMember.memberId 必须指向已存在的成员身份：$memberId" }
        require(rawName.isNotBlank()) { "WarMember.rawName 不能为空" }
        require(playerName.isNotBlank()) { "WarMember.playerName 不能为空" }
        require(rank >= 1) { "WarMember.rank 必须 ≥ 1：$rank" }
        require(totalStars >= 0) { "WarMember.totalStars 不能为负：$totalStars" }
    }

    val isPersisted: Boolean get() = id != NO_ID

    companion object {
        const val NO_ID: Long = 0L
    }
}
