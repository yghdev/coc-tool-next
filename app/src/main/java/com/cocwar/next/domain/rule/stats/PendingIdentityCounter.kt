package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarEventDetail

/**
 * 待确认身份计数（PRD FR-4.6 / 4.6.3）。
 *
 * 统计页横幅「本月有 N 条记录的成员身份为自动匹配，统计可能串号」的数据来源。
 * 只计数 `linkStatus = pending` 的参战记录，**不改变任何统计口径**。
 */
object PendingIdentityCounter {

    /** 范围内 `linkStatus = pending` 的参战记录条数。 */
    fun count(details: List<WarEventDetail>): Int =
        details.sumOf { detail ->
            detail.members.count { it.warMember.linkStatus == LinkStatus.PENDING }
        }

    /** 范围内存在待确认记录的事件 id，按 createdAt 升序（供横幅「去核对」跳转）。 */
    fun eventIds(details: List<WarEventDetail>): List<String> =
        details.inEventOrder()
            .filter { detail ->
                detail.members.any { it.warMember.linkStatus == LinkStatus.PENDING }
            }
            .map { it.event.id }
            .distinct()
}
