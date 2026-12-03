package cococr.jvm

import cococr.FrameLines
import cococr.FrameRowSignatures
import cococr.Geometry
import cococr.RgbImage
import cococr.RowFingerprint
import cococr.RowKey
import cococr.RowLines
import cococr.RowOverlapDedupe
import cococr.RowStrip
import cococr.RowStrips
import cococr.TraceMontage
import cococr.roster.RosterFrame
import cococr.roster.RosterGeometry
import java.io.File

/**
 * 裁剪 + 拼接长图样张（不联网）。
 *
 * 与 App 的行条带识别共用同一套几何，只是不发 OCR 请求：
 * 1. 逐帧定位面板与行分隔线，取批次共识行距（列表顶部那帧自算行距不可信）；
 * 2. 切出**完整行**条带，被截断的半行直接剔除（不上传也不拼）；
 * 3. 跨帧重叠去重只比物理相邻帧，重叠区保留后一帧那份；
 * 4. 按帧序 + 帧内行序纵向拼成一张长图。
 *
 * 战报与花名册两套几何分开走：战报用 [Geometry] + [RowStrips]，花名册用
 * [RosterGeometry]（名次徽章门控 + 贴边剔除），与 App 里两条流水线一致。
 *
 * @param files 截图路径，按滚动顺序传入（顺序决定长图行序）
 * @param outPath 长图输出路径（PNG）
 * @param roster true 走花名册几何
 */
fun runMontage(files: List<String>, outPath: String, roster: Boolean = false, dumpDir: String? = null): Int {
    if (files.isEmpty()) {
        println("montage 需要至少一张图片")
        return 1
    }
    val frames = ArrayList<Pair<String, JvmImage>>()
    var failures = 0
    for (pathText in files) {
        val file = File(pathText)
        val frame = try {
            JvmImage.load(file.absolutePath)
        } catch (e: Exception) {
            println("读取失败: " + pathText + " -> " + e.message)
            failures++
            continue
        }
        frames.add(file.name to frame)
    }
    val stripsByFrame = if (roster) {
        cropRosterRows(frames) { failures++ }
    } else {
        cropWarRows(frames) { failures++ }
    }

    // 调试用：把每帧切出的行条带原样落盘，便于离线分析阈值与对齐误差。
    if (dumpDir != null) {
        val root = File(dumpDir).apply { mkdirs() }
        val encoder = PngEncoderJvm()
        for ((name, strips) in stripsByFrame) {
            val dir = File(root, name.substringBeforeLast('.')).apply { mkdirs() }
            for (strip in strips) {
                File(dir, String.format("row_%02d.png", strip.index + 1))
                    .writeBytes(encoder.encode(strip.image))
            }
        }
        println("DUMP " + root.absolutePath)
    }

    // 空帧必须留在序列里：去重只比**物理相邻**的两帧，跨过空帧不算相邻。
    val signatures = stripsByFrame.map { (name, strips) ->
        FrameRowSignatures(name, strips.map { RowFingerprint.bandSignature(it.image) })
    }
    val dropped = RowOverlapDedupe.duplicates(signatures, RowOverlapDedupe.DEFAULT_THRESHOLD)
    val kept = ArrayList<RowStrip>()
    for ((name, strips) in stripsByFrame) {
        for (strip in strips) {
            if (RowKey(name, strip.index) !in dropped) kept.add(strip)
        }
    }
    println("OVERLAP dropped=" + dropped.size + " kept=" + kept.size)

    val montage = TraceMontage.compose(kept.map { it.image })
    if (montage == null) {
        println("没有可拼接的行")
        return 1
    }
    val out = File(outPath)
    out.parentFile?.mkdirs()
    out.writeBytes(PngEncoderJvm().encode(montage))
    println("MONTAGE " + out.absolutePath + " " + montage.width + "x" + montage.height + " rows=" + kept.size)
    return if (failures == 0) 0 else 1
}

/**
 * 战报：定位表格 → 批次共识行距 → 逐帧切行。
 *
 * 定位不到表格的帧（部落信息页、菜单页）原样保留为空列表，不参与去重比较。
 */
private fun cropWarRows(
    frames: List<Pair<String, JvmImage>>,
    onFailure: () -> Unit,
): List<Pair<String, List<RowStrip>>> {
    val prepared = ArrayList<PreparedFrame>()
    for ((name, frame) in frames) {
        val region = Geometry.cropRegion(frame)
        if (region == null) {
            println("无法定位表格: " + name)
            onFailure()
            continue
        }
        val (box, info) = region
        val crop = frame.crop(box[0], box[1], box[2] - 1, box[3] - 1)
        val panel = Geometry.panelBox(crop) ?: intArrayOf(0, 0, crop.width - 1, crop.height - 1)
        prepared.add(PreparedFrame(name, crop, info.rowCount, RowLines.scan(crop, panel)))
    }
    if (prepared.isEmpty()) return emptyList()
    val pitch = RowLines.consensusPitch(prepared.map { it.lines })
    val out = ArrayList<Pair<String, List<RowStrip>>>()
    for (frame in prepared) {
        val result = RowStrips.cropRows(
            frame.crop,
            intArrayOf(0, 0, frame.crop.width - 1, frame.crop.height - 1),
            frame.rowCount,
            pitch,
        )
        out.add(frame.name to result.strips)
        println(
            "ROWS " + frame.name + " rows=" + result.strips.size +
                " skipped=" + result.skippedIncomplete +
                " pitch=" + String.format(java.util.Locale.US, "%.1f", pitch),
        )
    }
    return out
}

/**
 * 花名册：面板 → 批次共识行距 → 名次徽章门控的行网格 → 整行条带。
 *
 * 行数与 App 的 NAME_CELL 路线一致；[RosterGeometry.rows] 内部已经剔掉贴屏幕黑边的半行。
 */
private fun cropRosterRows(
    frames: List<Pair<String, JvmImage>>,
    onFailure: () -> Unit,
): List<Pair<String, List<RowStrip>>> {
    val rosterFrames = frames.map { (name, image) -> RosterFrame(name, image) }
    val pitch = RosterGeometry.consensusPitch(rosterFrames.map { it.image })
    val out = ArrayList<Pair<String, List<RowStrip>>>()
    for (frame in rosterFrames) {
        val panel = RosterGeometry.panel(frame.image)
        if (panel == null) {
            println("未找到花名册面板: " + frame.name)
            onFailure()
            out.add(frame.name to emptyList())
            continue
        }
        val rows = RosterGeometry.rows(frame.image, panel, pitch)
        val strips = rows.mapIndexed { index, row ->
            RowStrip(index, row.top, row.bottom, RosterGeometry.rowStrip(frame.image, panel, row))
        }
        out.add(frame.name to strips)
        println(
            "ROWS " + frame.name + " rows=" + strips.size +
                " pitch=" + String.format(java.util.Locale.US, "%.1f", pitch),
        )
    }
    return out
}

/** 一帧的裁剪结果：原帧名、裁好的表格图、行数提示与行分隔线扫描结果。 */
private class PreparedFrame(
    val name: String,
    val crop: RgbImage,
    val rowCount: Int,
    val lines: FrameLines,
)
