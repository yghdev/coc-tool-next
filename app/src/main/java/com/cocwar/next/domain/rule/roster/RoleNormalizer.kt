package com.cocwar.next.domain.rule.roster

import com.cocwar.next.domain.model.Role
import java.util.Locale

/**
 * 职位归一化（PRD 6.7 / FR-6.9）。
 *
 * 游戏内显示与各种导入文本里的职位写法不统一，比较前统一：**小写、去连字符/下划线/空格**，
 * 再映射到 [Role]：
 *
 * | 归一值 | 可接受的写法 |
 * | ------ | ------------ |
 * | `leader` | `首领`、`leader`（大小写不敏感） |
 * | `coLeader` / `viceLeader` | `副首领`、`coLeader`、`viceLeader` 及其连字符/下划线/空格变体 |
 * | `elder` | `长老`、`长者`（PRD 明确二者等价）、`elder` |
 * | `member` | `成员`、`member` |
 *
 * 无法识别（如「长老级」）返回 null，由解析层按 FR-6.9 记 warning 并落 `member`。
 */
object RoleNormalizer {

    /** 分隔符：连字符、下划线、空白（PRD 6.7「去连字符/下划线」，空格是导入文本里的常见变体）。 */
    private val SEPARATORS = Regex("[\\s\\-_]+")

    /** 把原始职位文本归一为 [Role]；空值与无法识别的文本返回 null。 */
    fun normalize(rawRole: String?): Role? {
        val key = rawRole
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.replace(SEPARATORS, "")
            ?: return null
        if (key.isEmpty()) return null
        return when (key) {
            "首领", "leader" -> Role.LEADER
            "副首领", "coleader", "viceleader" -> Role.CO_LEADER
            "长老", "长者", "elder" -> Role.ELDER
            "成员", "member" -> Role.MEMBER
            else -> null
        }
    }
}
