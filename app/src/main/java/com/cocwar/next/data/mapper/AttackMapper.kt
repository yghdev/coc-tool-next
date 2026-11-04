package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.domain.model.Attack

/**
 * [AttackEntity] ↔ [Attack] 映射（PRD 4.2.4）。
 *
 * 列名 `attack_order` ↔ Domain 字段 `order`（避开 SQL 关键字），其余字段一一对应。
 * `rawStars` 只做展示/校验往返，**不参与任何求和**（PRD 4.7）。
 *
 * 写路径上 [Attack.warMemberId] 会被 Repository 覆盖为刚插入的 `WarMember.id`：
 * 新建参战记录时该字段在 Domain 构造器里必须 > 0，但只有数据库才知道真实 id。
 */
object AttackMapper {

    fun toDomain(entity: AttackEntity): Attack = Attack(
        id = entity.id,
        warMemberId = entity.warMemberId,
        order = entity.attackOrder,
        destruction = entity.destruction,
        opponentRank = entity.opponentRank,
        rawStars = entity.rawStars,
    )

    fun toEntity(attack: Attack): AttackEntity = AttackEntity(
        id = attack.id,
        warMemberId = attack.warMemberId,
        attackOrder = attack.order,
        destruction = attack.destruction,
        opponentRank = attack.opponentRank,
        rawStars = attack.rawStars,
    )
}
