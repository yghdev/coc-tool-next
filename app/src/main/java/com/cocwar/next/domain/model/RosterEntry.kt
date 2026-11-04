package com.cocwar.next.domain.model

/**
 * 在册条目（PRD 4.2.5）。
 *
 * 「在册」= Member 有 RosterEntry；离队 = 删除本行，Member 与历史战报保留（PRD 4.8）。
 * [sortOrder] 全局唯一、同级职位内展示顺序，用间隔 1024 分配，不足时重排。
 */
data class RosterEntry(
    /** 同时是主键与外键：一个身份最多一条在册记录。 */
    val memberId: Long,
    /** 统计与展示的权威职位来源（PRD 4.4）。 */
    val role: Role,
    /** 入册时间（epoch millis）；null = 未知，不猜。 */
    val joinedAt: Long? = null,
    val sortOrder: Int,
) {
    init {
        require(memberId > 0L) { "RosterEntry.memberId 必须指向已存在的成员身份：$memberId" }
        require(sortOrder >= 0) { "RosterEntry.sortOrder 不能为负：$sortOrder" }
        require(joinedAt == null || joinedAt > 0L) { "RosterEntry.joinedAt 必须为正数毫秒时间戳或 null：$joinedAt" }
    }
}
