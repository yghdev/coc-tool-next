package com.cocwar.next.domain.model

/**
 * 战报类型（PRD 4.2.1）。
 *
 * [wireValue] 是备份/CSV 契约里的取值（第 7 章冻结），数据库与序列化层都用它，
 * 不要用枚举的 `name` 直接落库（那样会变成大写 `WAR`，与契约不一致）。
 */
enum class WarType(val wireValue: String) {
    WAR("war"),
    LEAGUE("league"),
    ;

    /** 部落战 2 个进攻槽位，联赛 1 个（PRD FR-1.3 / 6.1）。 */
    val attackSlots: Int
        get() = when (this) {
            WAR -> 2
            LEAGUE -> 1
        }

    companion object {
        fun fromWire(value: String): WarType? = entries.firstOrNull { it.wireValue == value }
    }
}
