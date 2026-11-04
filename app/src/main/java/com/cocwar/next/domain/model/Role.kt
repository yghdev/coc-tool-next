package com.cocwar.next.domain.model

/**
 * 职位（PRD 4.2.5 / 6.7）。展示与统计一律以在册记录为准，
 * [com.cocwar.next.domain.model.WarMember.roleSnapshot] 只是历史快照。
 */
enum class Role(val wireValue: String) {
    LEADER("leader"),
    CO_LEADER("coLeader"),
    ELDER("elder"),
    MEMBER("member"),
    ;

    /** 花名册排序等级：首领 → 副首领 → 长老 → 成员（PRD FR-6.1）。 */
    val order: Int
        get() = when (this) {
            LEADER -> 0
            CO_LEADER -> 1
            ELDER -> 2
            MEMBER -> 3
        }

    companion object {
        /**
         * 严格按契约取值解析（大小写敏感，PRD 7.2）。
         * 脏输入的角色归一化见 `RoleNormalizer`（FR-6.9）。
         */
        fun fromWire(value: String): Role? = entries.firstOrNull { it.wireValue == value }
    }
}
