package com.cocwar.next.feature.backup

import java.util.Locale

/**
 * 本机存储占用的展示格式化（PRD FR-8.7）。
 *
 * 纯函数、不依赖 Android：KB / MB / GB 均保留 1 位小数，B 为整数；
 * 数据来自 [com.cocwar.next.domain.storage.StorageInfo]（Repository 探测，UI 不碰 File）。
 */
object StorageInfoFormat {

    private const val KB = 1024.0
    private const val MB = KB * 1024.0
    private const val GB = MB * 1024.0

    /** 例：`0 B` / `999 B` / `1.0 KB` / `1.5 MB` / `2.0 GB`。 */
    fun formatBytes(bytes: Long): String {
        require(bytes >= 0L) { "存储占用不能为负：$bytes" }
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> oneDecimal(bytes / KB, "KB")
            bytes < 1024L * 1024L * 1024L -> oneDecimal(bytes / MB, "MB")
            else -> oneDecimal(bytes / GB, "GB")
        }
    }

    private fun oneDecimal(value: Double, unit: String): String =
        String.format(Locale.ROOT, "%.1f %s", value, unit)
}
