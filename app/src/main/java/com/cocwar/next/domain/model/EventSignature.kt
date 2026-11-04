package com.cocwar.next.domain.model

/**
 * 已存在战报的「导入查重签名」（PRD FR-1.7）。
 *
 * 只包含查重所需的最小信息：事件身份/名称/类型/业务时间 + 本场成员原始名集合。
 * 由 data 层按「同类型 + 同东八区自然日」查询组装，domain 检测器只做纯计算。
 */
data class EventSignature(
    val eventId: String,
    val eventName: String,
    val type: WarType,
    val createdAt: Long,
    /** 本场成员原始名（`WarMember.rawName`）集合；查重时不使用显示名/编号。 */
    val memberRawNames: Set<String>,
) {
    init {
        require(eventId.isNotBlank()) { "eventId 不能为空" }
        require(eventName.isNotBlank()) { "eventName 不能为空" }
        require(createdAt > 0L) { "createdAt 必须为正数毫秒时间戳" }
    }
}
