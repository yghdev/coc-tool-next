package com.cocwar.next.domain.export

/**
 * 备份提醒（PRD FR-8.6）。
 *
 * 黄条出现条件：**有数据**、且
 * - 从未导出过 → [Kind.NEVER_EXPORTED]；或
 * - 距上次导出 **> 14 天**，且期间内容指纹（`logicalHash`）发生变化 → [Kind.STALE_AND_CHANGED]。
 *
 * 「有数据变动」用 `logicalHash` 与 `lastExportHash` 比较，不用文件时间戳（PRD FR-8.6）。
 * 纯函数：不读时间、不读 DataStore；`now` 与两个 hash 都由调用方从 DataStore 读出后传入。
 */
data class BackupReminder(
    val kind: Kind,
    /** 距上次导出的整天数（向下取整；从未导出为 null；负时间差按 0 天）。 */
    val daysSinceExport: Long?,
    /** 期间数据是否发生变化（从未导出按 true 处理：有数据但没有备份）。 */
    val dataChanged: Boolean,
) {
    enum class Kind {
        /** 有数据但从未导出过备份。 */
        NEVER_EXPORTED,

        /** 超过阈值天数且数据已变化，需要提醒备份。 */
        STALE_AND_CHANGED,
    }
}

/** 备份提醒判定策略（PRD FR-8.6）。 */
object BackupReminderPolicy {

    /** 提醒阈值：严格大于 14 天才提醒（第 14 天当天不提醒）。 */
    const val THRESHOLD_DAYS: Long = 14L

    private const val MILLIS_PER_DAY: Long = 86_400_000L

    /**
     * 计算是否需要备份提醒。
     *
     * @param nowMillis 当前时间（调用方传入，便于测试）。
     * @param lastExportAt 上次导出时刻；null = 从未导出。
     * @param lastExportHash 上次导出时的 logicalHash；null = 无法比较（按「已变化」处理，宁多提醒）。
     * @param currentHash 当前库内容的 logicalHash。
     * @param hasData 当前库里是否有任何数据；空库不提醒。
     * @return 需要提醒时返回 [BackupReminder]，否则 null。
     */
    fun evaluate(
        nowMillis: Long,
        lastExportAt: Long?,
        lastExportHash: String?,
        currentHash: String,
        hasData: Boolean,
    ): BackupReminder? {
        if (!hasData) return null
        if (lastExportAt == null) {
            return BackupReminder(
                kind = BackupReminder.Kind.NEVER_EXPORTED,
                daysSinceExport = null,
                dataChanged = true,
            )
        }

        // 负时间差（设备时钟回拨/数据异常）按 0 天处理。
        val elapsedMillis = maxOf(0L, nowMillis - lastExportAt)
        val daysSinceExport = elapsedMillis / MILLIS_PER_DAY
        // 没有上次指纹时无法证明「没变化」：数据安全优先，按已变化处理。
        val dataChanged = lastExportHash == null || lastExportHash != currentHash

        if (daysSinceExport > THRESHOLD_DAYS && dataChanged) {
            return BackupReminder(
                kind = BackupReminder.Kind.STALE_AND_CHANGED,
                daysSinceExport = daysSinceExport,
                dataChanged = true,
            )
        }
        return null
    }
}
