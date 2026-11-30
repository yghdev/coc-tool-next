package com.cocwar.next.core.platform.capture

import com.cocwar.next.domain.capture.RetentionEntry
import com.cocwar.next.domain.capture.ScreenshotCleanupPlan
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.capture.ScreenshotRetention
import com.cocwar.next.domain.capture.ScreenshotRetentionPolicy
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 截图保留期清理的执行者（PRD FR-11.8）。
 *
 * 判定全在纯函数 [ScreenshotRetentionPolicy] 里；这里只负责「读图库 → 算计划 → 删文件」。
 * 放在 platform 层是因为它必须碰文件系统与图库索引，而 domain 必须保持纯 Kotlin。
 */
@Singleton
class ScreenshotCleanup @Inject constructor(
    private val gallery: ScreenshotGallery,
    private val index: ScreenshotIndexRepository,
) {

    /**
     * 执行一次清理。
     *
     * @param retention 用户设置的保留期；[ScreenshotRetention.NEVER] 时什么都不做
     * @param importedBatchIds 已导入战报/花名册的批次 id
     * @param nowMillis 当前时刻（注入便于测试）
     * @return 实际删掉的计划；没删任何东西时是空计划
     */
    suspend fun run(
        retention: ScreenshotRetention,
        importedBatchIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis(),
    ): ScreenshotCleanupPlan {
        if (retention.isNever) return EMPTY
        val entries = runCatching { gallery.list() }.getOrDefault(emptyList())
        if (entries.isEmpty()) return EMPTY
        val kinds = runCatching { index.observeAll().first() }
            .getOrDefault(emptyList())
            .associate { it.batchId to it.kind }
        val plan = ScreenshotRetentionPolicy.plan(
            entries = entries.map {
                RetentionEntry(
                    fileName = it.fileName,
                    capturedAtMillis = it.capturedAtMillis,
                    sizeBytes = it.sizeBytes,
                )
            },
            kindOf = { batchId -> kinds[batchId] },
            importedBatchIds = importedBatchIds,
            retention = retention,
            nowMillis = nowMillis,
        )
        if (plan.isEmpty) return plan
        plan.fileNames.forEach { fileName -> runCatching { gallery.delete(fileName) } }
        // 索引行跟着批次一起清：图没了还留着分类，下次进图库会看到幽灵批次。
        // prune 的参数是「图库里还剩哪些批次」，删完之后重新扫一次即可。
        runCatching { index.prune(remainingBatchIds()) }
        return plan
    }

    /** 删完之后图库里还剩的批次 id（prune 需要「应存在」的完整集合）。 */
    private suspend fun remainingBatchIds(): Set<String> {
        val left = runCatching { gallery.list() }.getOrDefault(emptyList())
        return ScreenshotGrouping.group(left).map { it.groupId }.toSet()
    }

    private companion object {
        val EMPTY = ScreenshotCleanupPlan(emptyList(), emptyList(), 0L)
    }
}
