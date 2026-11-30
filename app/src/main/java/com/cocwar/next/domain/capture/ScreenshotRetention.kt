package com.cocwar.next.domain.capture

/**
 * 截图保留期（PRD FR-11.8）：已导入战报的截图批次要保留多久。
 *
 * 为什么只清理「已导入」的批次：截图是识别的原始输入，一旦这场战报已经落库、
 * 并且有溯源长图作为「当初上传了什么」的证据，原图就只剩占空间的作用；
 * 但**没导入过的批次永远不自动删**——那是用户还没处理完的材料，删了就白截了。
 */
enum class ScreenshotRetention(val wireValue: String, val days: Int) {
    /** 从不自动清理：所有截图都由用户手动删。 */
    NEVER("never", -1),
    DAYS_1("d1", 1),
    DAYS_3("d3", 3),
    DAYS_7("d7", 7),
    DAYS_14("d14", 14),
    DAYS_30("d30", 30),
    ;

    val isNever: Boolean get() = this == NEVER

    companion object {
        /** 默认保留 7 天：够用户回头补录，又不会把图库堆成垃圾场。 */
        val DEFAULT: ScreenshotRetention = DAYS_7

        /** 从未设置过或存值损坏时回落默认值。 */
        fun fromWireValue(value: String?): ScreenshotRetention =
            entries.firstOrNull { it.wireValue == value } ?: DEFAULT
    }
}

/**
 * 一次清理决策：哪些截图该删、能腾出多少空间。
 *
 * 纯数据，不含任何 Android 依赖，便于 JVM 单测。
 */
data class ScreenshotCleanupPlan(
    /** 要删除的截图文件名（整批删除时是整批的全部帧）。 */
    val fileNames: List<String>,
    /** 将被清理的批次 id（用于同步删索引行）。 */
    val batchIds: List<String>,
    /** 这些文件的总字节数。 */
    val bytes: Long,
) {
    val isEmpty: Boolean get() = fileNames.isEmpty()
}

/** 保留期判定用的最小条目（与图库读模型解耦，避免 domain 依赖 Android 类）。 */
data class RetentionEntry(
    val fileName: String,
    val capturedAtMillis: Long,
    val sizeBytes: Long,
)

/**
 * 截图保留期清理规则（PRD FR-11.8）。
 *
 * 纯函数：输入「图库条目 + 批次类型 + 已导入批次 + 保留期 + 当前时刻」，
 * 输出要删哪些文件。所有判定都在这里，界面与仓库只负责执行。
 */
object ScreenshotRetentionPolicy {

    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    private val EMPTY = ScreenshotCleanupPlan(emptyList(), emptyList(), 0L)

    /**
     * 计算清理计划。
     *
     * @param entries 图库里的全部截图（文件名、保存时刻、字节数）
     * @param kindOf 批次 id → 类型；null 表示还没分类
     * @param importedBatchIds 已经导入成战报/花名册的批次 id
     * @param retention 用户设置的保留期
     * @param nowMillis 当前时刻（注入便于测试）
     */
    fun plan(
        entries: List<RetentionEntry>,
        kindOf: (String) -> ScreenshotKind?,
        importedBatchIds: Set<String>,
        retention: ScreenshotRetention,
        nowMillis: Long,
    ): ScreenshotCleanupPlan {
        if (retention.isNever) return EMPTY
        val cutoff = nowMillis - retention.days * MILLIS_PER_DAY
        // 只处理「已导入 + 分类明确」的批次：未导入的是待处理材料，类型未知的还要用户先分类。
        val candidates = entries
            .filter { it.capturedAtMillis <= cutoff }
            .filter { entry ->
                val groupId = batchIdOf(entry.fileName) ?: return@filter false
                groupId in importedBatchIds && kindOf(groupId) != null
            }
        if (candidates.isEmpty()) return EMPTY
        val batchIds = candidates.mapNotNull { batchIdOf(it.fileName) }.distinct()
        return ScreenshotCleanupPlan(
            fileNames = candidates.map { it.fileName },
            batchIds = batchIds,
            bytes = candidates.sumOf { it.sizeBytes },
        )
    }

    /**
     * 从文件名解析批次 id。
     *
     * 命名约定与 [ScreenshotGrouping] 一致：`shot_<批次时间戳>_<帧序号>.png`；
     * 旧版 `file:` 前缀的图各自成组，这里同样按文件名本身当批次 id。
     */
    fun batchIdOf(fileName: String): String? {
        val name = fileName.substringBeforeLast('.')
        val parts = name.split('_')
        if (parts.size < 3 || parts[0] != "shot") {
            return if (name.startsWith("file:")) name else null
        }
        return parts[1].takeIf { it.isNotEmpty() }
    }
}
