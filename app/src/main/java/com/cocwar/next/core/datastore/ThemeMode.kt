package com.cocwar.next.core.datastore

/**
 * 主题模式（PRD FR-10.1 的「明暗」部分；多风格色板属后续阶段）。
 *
 * [wireValue] 是持久化用的稳定标识：偏好里存字符串而不是枚举 `name`，
 * 后续重命名枚举常量不会让用户的主题偏好静默失效（PRD FR-10.1「风格 ID 是稳定标识」同一原则）。
 *
 * 主题偏好属于 **UI 偏好**，不进入备份（PRD 7.8 明确列出「UI 偏好（主题、显示密度、筛选状态）不备份」）。
 */
enum class ThemeMode(val wireValue: String) {
    /** 跟随系统深色设置（默认值）。 */
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    ;

    companion object {
        /** 未知或损坏的持久化值回退到 [SYSTEM]，而不是抛异常导致启动失败。 */
        fun fromWireValue(value: String?): ThemeMode =
            entries.firstOrNull { it.wireValue == value } ?: SYSTEM
    }
}
