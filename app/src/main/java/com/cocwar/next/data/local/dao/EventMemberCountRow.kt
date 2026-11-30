package com.cocwar.next.data.local.dao

/**
 * 「某场战报有多少成员」的轻量投影（PRD FR-2.1 列表行）。
 *
 * 列表页只需要成员数，不需要整场详情；用一次 GROUP BY 聚合替代逐场读详情，
 * 避免 20 场 = 20 次事务读的 N+1。
 */
data class EventMemberCountRow(
    val eventId: String,
    val memberCount: Int,
)
