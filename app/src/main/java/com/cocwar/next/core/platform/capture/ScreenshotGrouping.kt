package com.cocwar.next.core.platform.capture

/**
 * 一次滚动截屏产出的多张图 → 一个分组。
 *
 * 文件名约定：`shot_<批次时间戳>_<帧序号>.png`（帧序号从 01 起，按截图顺序）。
 * 老版本存的是 `.jpg`（有损），解析同时认两种扩展名，旧图不会消失，只是各自成组。
 * 因此升级后旧图不会消失，只是各自成组。
 */
data class ScreenshotGroup(
    val groupId: String,
    /** 按帧序号升序（看图时是「从上往下」的原始顺序）。 */
    val entries: List<ScreenshotEntry>,
) {
    /** 分组时间取第一帧的保存时间（批次开始时刻）。 */
    val capturedAtMillis: Long get() = entries.minOfOrNull { it.capturedAtMillis } ?: 0L

    /** 分组总大小（用于图库汇总展示）。 */
    val totalBytes: Long get() = entries.sumOf { it.sizeBytes }

    val isSingle: Boolean get() = entries.size == 1
}

/**
 * 截图分组（PRD FR-11.5）。
 *
 * 滚动截屏一次会连续存 2~12 张，图库必须按批分组展示，否则用户看到的是一堆
 * 时间几乎相同、外观相似的图，分不清哪几张是同一场比赛。
 *
 * 纯函数、不碰 Android，可直接 JVM 单测。
 */
object ScreenshotGrouping {

    /** 旧版/未知命名：每张图各自成组，id 用文件名保证稳定。 */
    private const val LEGACY_PREFIX = "file:"

    /**
     * 把截图列表按批次分组。
     *
     * @return 按时间倒序的分组（最新批次在前），组内按帧序号升序
     */
    fun group(entries: List<ScreenshotEntry>): List<ScreenshotGroup> =
        entries
            .groupBy { parse(it.fileName)?.groupId ?: "$LEGACY_PREFIX${it.fileName}" }
            .map { (groupId, files) ->
                ScreenshotGroup(
                    groupId = groupId,
                    entries = files.sortedWith(
                        compareBy(
                            { parse(it.fileName)?.index ?: 0 },
                            { it.capturedAtMillis },
                            { it.fileName },
                        ),
                    ),
                )
            }
            .sortedWith(
                compareByDescending<ScreenshotGroup> { it.capturedAtMillis }
                    .thenByDescending { it.entries.size },
            )

    /**
     * 解析文件名里的批次与帧序号；不符合约定返回 null。
     *
     * 只接受纯数字批次号，避免把用户/其他来源的任意文件名拼进分组键。
     */
    fun parse(fileName: String): ParsedName? {
        val base = fileName.substringBeforeLast('.', fileName)
        val parts = base.split('_')
        if (parts.size < 2 || parts.first() != PREFIX) return null
        val groupId = parts[1].takeIf { token -> token.isNotEmpty() && token.all(Char::isDigit) }
            ?: return null
        // 第二段缺失 = 旧版单张；有值但非法也按单张处理，不让一张脏文件拖垮整组。
        val index = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return ParsedName(groupId = groupId, index = index)
    }

    /** 生成滚动截屏的文件名（帧序号两位，保证字典序 = 顺序）。 */
    fun fileName(groupId: Long, index: Int): String =
        "${PREFIX}_${groupId}_${index.toString().padStart(2, '0')}.png"

    data class ParsedName(val groupId: String, val index: Int)

    private const val PREFIX = "shot"
}
