package com.cocwar.next.domain.model

/**
 * 成员身份关联状态（PRD 4.2.3 / FR-1.10）。
 *
 * - [CONFIRMED]：唯一命中或用户新建/纠正过，直接采信。
 * - [PENDING]：同名多候选按顺序预选，属于启发式结果，必须让用户看见并可纠正。
 */
enum class LinkStatus(val wireValue: String) {
    CONFIRMED("confirmed"),
    PENDING("pending"),
    ;

    companion object {
        fun fromWire(value: String): LinkStatus? = entries.firstOrNull { it.wireValue == value }

        /** 备份缺列时的契约兜底：按已确认处理（PRD 7.2）。 */
        fun fromWireOrDefault(value: String?): LinkStatus =
            value?.let(::fromWire) ?: CONFIRMED
    }
}
