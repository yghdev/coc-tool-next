package com.cocwar.next.feature.imports

import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import com.cocwar.next.domain.capture.ScreenshotKind

/**
 * 一批截图在导入页的展示模型（UI-DESIGN-SPEC 7.7.3）。
 *
 * 一批 = 一次滚动截屏（[ScreenshotGrouping] 的分组），导入页只认整批：
 * 不允许跨批次混选、也不允许剔除单张（坏帧属于截屏链路的问题）。
 */
internal data class ScreenshotBatchUi(
    val groupId: String,
    val capturedAtMillis: Long,
    val frames: List<ScreenshotFrameUi>,
) {
    val count: Int get() = frames.size

    /** 缩略图行最多 4 张，其余折成「+N」。 */
    val previewFrames: List<ScreenshotFrameUi> get() = frames.take(MAX_PREVIEW_FRAMES)

    val hiddenCount: Int get() = (count - MAX_PREVIEW_FRAMES).coerceAtLeast(0)

    /** 选中批次时需要分享给外部 AI 的文件名（顺序即帧序）。 */
    val fileNames: List<String> get() = frames.map { it.fileName }
}

/** 一帧：文件名 + 解码用绝对路径（文件已删时 path 为 null）。 */
internal data class ScreenshotFrameUi(
    val fileName: String,
    val path: String?,
)

/** 缩略图行最多显示的张数（spec 7.7.3：最多 4 张 + 「+N」）。 */
internal const val MAX_PREVIEW_FRAMES = 4

/**
 * 把图库条目转成批次列表（最新在前）。
 *
 * 路径在这里一次性解析：逐个文件 stat，次数等于图库张数，远低于在组合期反复调用。
 */
internal fun toBatches(
    entries: List<ScreenshotEntry>,
    kindOf: (String) -> ScreenshotKind? = { null },
    includeKind: ScreenshotKind? = null,
    pathOf: (String) -> String?,
): List<ScreenshotBatchUi> = ScreenshotGrouping.group(entries)
    .filter { group -> includeKind == null || kindOf(group.groupId) == includeKind }
    .map { group ->
    ScreenshotBatchUi(
        groupId = group.groupId,
        capturedAtMillis = group.capturedAtMillis,
        frames = group.entries.map { ScreenshotFrameUi(it.fileName, pathOf(it.fileName)) },
    )
}

/**
 * 可选的批次：剔除已经导入过的（阶段3B）。
 *
 * 一个批次最多落一场战报，所以已导入批次在材料卡和选择器里都不能再选。
 */
internal fun availableBatches(
    batches: List<ScreenshotBatchUi>,
    importedGroupIds: Set<String>,
): List<ScreenshotBatchUi> = batches.filterNot { it.groupId in importedGroupIds }

/**
 * 解析当前选中的批次：显式选择优先，否则最新一批，并且**跳过已导入的批次**。
 *
 * 显式选择的批次可能已被删除（图库清理 / 战报保存后清理）或刚刚导入过，
 * 这时回落到下一批可用的，而不是让材料卡空着或让用户重复导入。
 */
internal fun resolveSelectedBatch(
    batches: List<ScreenshotBatchUi>,
    selectedGroupId: String?,
    importedGroupIds: Set<String> = emptySet(),
): ScreenshotBatchUi? {
    val available = availableBatches(batches, importedGroupIds)
    return available.firstOrNull { it.groupId == selectedGroupId } ?: available.firstOrNull()
}

/** 材料卡空态：图库里还有截图，但都已经导入过（阶段3B）。 */
internal data class ScreenshotMaterialEmpty(
    /** 最新那批已导入批次的「第 N 场」：文案直接说清「最近一批已导入第 N 场」。 */
    val latestImportedOrdinal: Int,
)

/**
 * 材料卡空态判定：只有「图库非空且全部导入过」才返回空态。
 *
 * 真正的空图库仍走原来的「还没有截图材料」文案——两种空态的处置动作完全不同
 * （一个要用户去截屏，一个要用户换一批或改用 CSV）。
 */
internal fun screenshotMaterialEmpty(
    batches: List<ScreenshotBatchUi>,
    importedBatches: Map<String, Int>,
): ScreenshotMaterialEmpty? {
    if (batches.isEmpty()) return null
    if (batches.any { it.groupId !in importedBatches }) return null
    val latestOrdinal = batches.firstNotNullOfOrNull { batch -> importedBatches[batch.groupId] }
        ?: return null
    return ScreenshotMaterialEmpty(latestImportedOrdinal = latestOrdinal)
}