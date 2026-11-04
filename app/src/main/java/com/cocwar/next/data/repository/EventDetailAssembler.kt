package com.cocwar.next.data.repository

import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.local.entity.WarMemberEntity
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks

/**
 * 把「事件行 + 参战行 + 进攻行」组装成 [WarEventDetail]（PRD FR-3.3 / 6.5）。
 *
 * 详情读路径与事务内的汇总重算共用这一个函数，保证：
 * - 成员按 `rank` 升序（= 游戏截图行序，不再重排）；
 * - 进攻按 `attack_order` 升序；
 * - 没有进攻行的成员得到空列表（空刀成员不是"没有这个人"）。
 *
 * 输入排序由 DAO 的 `ORDER BY` 保证（[com.cocwar.next.data.local.dao.WarMemberDao.getByEvent]、
 * [com.cocwar.next.data.local.dao.AttackDao.getByEvent]），这里只做分组，不再排序。
 */
internal object EventDetailAssembler {

    fun assemble(
        eventEntity: WarEventEntity,
        memberEntities: List<WarMemberEntity>,
        attackEntities: List<AttackEntity>,
    ): WarEventDetail {
        val attacksByWarMemberId: Map<Long, List<Attack>> = attackEntities
            .groupBy { entity -> entity.warMemberId }
            .mapValues { (_, entities) -> entities.map(AttackMapper::toDomain) }

        val members = memberEntities.map { memberEntity ->
            val warMember = WarMemberMapper.toDomain(memberEntity)
            WarMemberWithAttacks(
                warMember = warMember,
                attacks = attacksByWarMemberId[warMember.id].orEmpty(),
            )
        }
        return WarEventDetail(
            event = WarEventMapper.toDomain(eventEntity),
            members = members,
        )
    }
}
