package com.cocwar.next.domain.capture

/** 截图批次类型（PRD FR-11.5 扩展）。 */
enum class ScreenshotKind {
    WAR,
    ROSTER,
    UNKNOWN,
    ;

    companion object {
        fun fromStorage(value: String?): ScreenshotKind =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}

/** 分类结果：两个特征行数只用于诊断/置信度，不参与业务判断。 */
data class ScreenshotKindDecision(
    val kind: ScreenshotKind,
    val leftGreenRows: Int,
    val rightGoldRows: Int,
) {
    companion object {
        /** 绿行 >=3 → 花名册；否则金行 >=3 → 战报；否则未分类。 */
        fun decide(leftGreenRows: Int, rightGoldRows: Int): ScreenshotKindDecision = ScreenshotKindDecision(
            kind = when {
                leftGreenRows >= 3 -> ScreenshotKind.ROSTER
                rightGoldRows >= 3 -> ScreenshotKind.WAR
                else -> ScreenshotKind.UNKNOWN
            },
            leftGreenRows = leftGreenRows,
            rightGoldRows = rightGoldRows,
        )
    }
}
