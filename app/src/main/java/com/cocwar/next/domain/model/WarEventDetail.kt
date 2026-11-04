package com.cocwar.next.domain.model

/**
 * 一条参战记录及其全部进攻（读模型 / 事务写模型）。
 *
 * 读路径上 [WarMember.id] 与 [Attack.warMemberId] 都已落库且互相一致。
 *
 * 写路径（Repository 事务保存）传入的是「尚未落库」的参战记录：
 * [WarMember.id] 可以为 0；而 [Attack.warMemberId] 仍必须满足
 * [Attack] 的模型约束（> 0），它是一个**占位值**——Repository 会忽略它，
 * 改用插入 [WarMember] 后拿到的真实自增 id 回填，再写入进攻表。
 * 这样模型层不需要为「写草稿」放宽主外键约束，读路径也不会出现 0 值。
 */
data class WarMemberWithAttacks(
    val warMember: WarMember,
    val attacks: List<Attack> = emptyList(),
) {
    init {
        require(attacks.size <= WarType.WAR.attackSlots) {
            "一条参战记录最多 2 个进攻槽位：${attacks.size}"
        }
        require(attacks.map { it.order }.distinct().size == attacks.size) {
            "同一成员的进攻 order 必须唯一：${attacks.map { it.order }}"
        }
    }
}

/**
 * 一场战报的完整读模型（详情页/校验用），成员按 [WarMember.rank] 升序。
 */
data class WarEventDetail(
    val event: WarEvent,
    val members: List<WarMemberWithAttacks>,
) {
    init {
        require(members.all { it.warMember.eventId == event.id }) {
            "WarEventDetail 中存在不属于该场次的参战记录"
        }
    }
}
