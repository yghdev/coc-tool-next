package com.cocwar.next.domain.model

/**
 * 成员身份（PRD 4.2.2）。
 *
 * 这是「这个人是谁」的唯一稳定标识：
 * - [key] 跨备份/跨设备识别同一个人的稳定 UUID，创建后永不修改；
 * - [canonicalName] 是当前推荐显示名，全局唯一（同名编号只用于本场展示，不是身份）。
 *
 * Member 不带职位、不带入册时间——那些属于 [RosterEntry]。
 * 名称不是身份：同名成员可以各自拥有不同 [canonicalName]（如「余味」「余味1」），
 * 跨场关联一律用 [id]/[key]，不得用名字或编号后缀。
 */
data class Member(
    /** 0 表示尚未落库（新建时由 Repository 分配自增主键）。 */
    val id: Long = NO_ID,
    val key: String,
    val canonicalName: String,
    /** epoch millis：该身份第一次被创建的时间。 */
    val createdAt: Long,
) {
    init {
        require(id >= NO_ID) { "Member.id 不能为负：$id" }
        require(key.isNotBlank()) { "Member.key 不能为空" }
        require(canonicalName.isNotBlank()) { "Member.canonicalName 不能为空" }
        require(createdAt > 0L) { "Member.createdAt 必须是正数毫秒时间戳：$createdAt" }
    }

    val isPersisted: Boolean get() = id != NO_ID

    companion object {
        const val NO_ID: Long = 0L
    }
}
