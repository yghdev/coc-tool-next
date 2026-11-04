package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarEventDetail

/**
 * 统计/赛季计算器统一的「按月内时间顺序」排序（PRD 6.5）。
 *
 * 战报情况卡片编号 01 = 当月最早一场，所以事件必须按 `createdAt` 升序；
 * `createdAt` 相同时用战报名、事件 id 兜底，保证结果稳定、可测试。
 */
internal val EVENT_DETAIL_ORDER: Comparator<WarEventDetail> =
    compareBy<WarEventDetail> { it.event.createdAt }
        .thenBy { it.event.name }
        .thenBy { it.event.id }

/** 按 PRD 6.5 的事件顺序（createdAt 升序）排列，不修改入参。 */
internal fun List<WarEventDetail>.inEventOrder(): List<WarEventDetail> = sortedWith(EVENT_DETAIL_ORDER)
