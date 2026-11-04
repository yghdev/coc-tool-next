package com.cocwar.next.domain.rule.naming

/**
 * 战报名的界面展示（PRD FR-2.1 / 附录 A）：
 * 标准 SAABBCC 名统一显示为「第 N 场」，非标准名原样显示。
 */
object WarNameFormatter {

    fun displayName(rawName: String): String {
        val standard = WarNaming.parse(rawName) ?: return rawName
        return "第 ${standard.sequence} 场"
    }
}
