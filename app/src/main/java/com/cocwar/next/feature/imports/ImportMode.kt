package com.cocwar.next.feature.imports

/**
 * 导入模式（UI-DESIGN-SPEC v2.4 §7.7.2）：只决定「CSV 怎么来」，
 * 不改变校验与保存——两条路最终都收敛成同一份 CSV 文本。
 *
 * 首次进入默认 [CSV]（兼容既有 CSV 用户）；用户切换后记忆在 DataStore，
 * 从截屏通知进入时由调用方临时强制 [SCREENSHOT]（不改偏好）。
 */
enum class ImportMode(val wireValue: String) {
    SCREENSHOT("screenshot"),
    CSV("csv"),
    ;

    companion object {
        fun fromWireValue(value: String?): ImportMode =
            entries.firstOrNull { it.wireValue == value } ?: CSV
    }
}
