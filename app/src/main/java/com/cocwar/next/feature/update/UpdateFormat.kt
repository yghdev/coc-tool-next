package com.cocwar.next.feature.update

import java.util.Locale

/**
 * 应用内更新的界面换算（纯函数，JVM 直测）。
 *
 * 这些数字只是给人看的量级（「4.8 MB」「38%」），统一在这里算，
 * 避免弹窗、进度条、版本行各写一套四舍五入。
 */
object UpdateFormat {

    /** 字节 → "4.8"（MiB，一位小数）。 */
    fun sizeMib(bytes: Long): String {
        if (bytes <= 0L) return "0.0"
        val mib = bytes / 1024.0 / 1024.0
        return String.format(Locale.ROOT, "%.1f", mib)
    }

    /** 下载进度 → 0..100 的整数（向下取整；不足 1% 时显示 0 而不是 1，避免「没下完就 100%」）。 */
    fun progressPercent(downloaded: Long, total: Long): Int {
        if (total <= 0L) return 0
        val percent = (downloaded.toDouble() / total * 100).toInt()
        return percent.coerceIn(0, 100)
    }

    /** 清单里的更新日志 → 最多 [maxLines] 行（超出由界面给「查看完整更新日志」）。 */
    fun notesLines(notes: String?, maxLines: Int = 6): List<String> {
        if (notes.isNullOrBlank()) return emptyList()
        return notes.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(maxLines)
            .toList()
    }

    /** 更新日志行数是否超过展示上限（决定要不要给外跳入口）。 */
    fun notesTruncated(notes: String?, maxLines: Int = 6): Boolean {
        if (notes.isNullOrBlank()) return false
        return notes.lineSequence().count { it.isNotBlank() } > maxLines
    }

    /** 上次检查时间：只给「MM-DD HH:mm」，今年的年份不必重复。 */
    fun lastCheckedLabel(epochMillis: Long, zone: java.time.ZoneOffset = java.time.ZoneOffset.ofHours(8)): String {
        val at = java.time.Instant.ofEpochMilli(epochMillis).atOffset(zone)
        val month = at.monthValue.toString().padStart(2, '0')
        val day = at.dayOfMonth.toString().padStart(2, '0')
        val hour = at.hour.toString().padStart(2, '0')
        val minute = at.minute.toString().padStart(2, '0')
        return month + "-" + day + " " + hour + ":" + minute
    }
}
