package cococr.jvm

import cococr.FrameRowSignatures
import cococr.Geometry
import cococr.RowFingerprint
import cococr.RowKey
import cococr.RowOverlapDedupe
import cococr.RowStrips
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * 真实截图裁剪样张（人工检查用，不联网）：
 * - <stem>/row_XX.png：每条成员行 1536×130 条带；
 * - <stem>_crop.png：整表裁剪区域；
 * - <stem>_boxes.png：原图上用红框标出保留的每行；
 * - <stem>_montage.png：所有保留条带纵向拼接（左侧行号）。
 */
fun runStrips(files: List<String>, outDir: String? = null): Int {
    val out = File(outDir ?: "row-strips").apply { mkdirs() }
    var failures = 0
    val signatures = ArrayList<FrameRowSignatures>()
    for (pathText in files) {
        val path = File(pathText)
        val original = try {
            ImageIO.read(path)
        } catch (e: Exception) {
            println("读取失败: " + path + " -> " + e.message)
            failures++
            continue
        }
        if (original == null) {
            println("不是图片: " + path)
            failures++
            continue
        }
        val frame = JvmImage.load(path.absolutePath)
        val region = Geometry.cropRegion(frame)
        if (region == null) {
            println("无法定位表格: " + path.name)
            failures++
            continue
        }
        val (box, info) = region
        val table = frame.crop(box[0], box[1], box[2] - 1, box[3] - 1)
        val result = RowStrips.cropRows(
            table,
            intArrayOf(0, 0, table.width - 1, table.height - 1),
            info.rowCount,
        )
        println(
            "ROWS " + path.name + " box=" + box.toList() +
                " panel=" + Geometry.panelBox(frame)?.toList() +
                " rows=" + result.strips.size + " skipped=" + result.skippedIncomplete +
                " " + result.strips.map { it.top.toString() + ".." + it.bottom },
        )
        signatures += FrameRowSignatures(path.name, result.strips.map { RowFingerprint.bandSignature(it.image) })
        val stem = path.nameWithoutExtension
        val stripDir = File(out, stem).apply { mkdirs() }
        val stripFiles = ArrayList<File>()
        for (strip in result.strips) {
            val png = PngEncoderJvm().encode(strip.image)
            val file = File(stripDir, String.format("row_%02d.png", strip.index + 1))
            file.writeBytes(png)
            stripFiles.add(file)
        }
        ImageIO.write(toBuffered(table), "png", File(out, stem + "_crop.png"))
        ImageIO.write(boxesOnOriginal(original, box, result.strips), "png", File(out, stem + "_boxes.png"))
        ImageIO.write(montage(stripFiles), "png", File(out, stem + "_montage.png"))
        println(
            "% " + path.name + " rows=" + result.strips.size +
                " skipped=" + result.skippedIncomplete +
                " out=" + out.absolutePath,
        )
    }
    if (signatures.size > 1) {
        val dropped = RowOverlapDedupe.duplicates(signatures, RowOverlapDedupe.DEFAULT_THRESHOLD)
        val total = signatures.sumOf { it.rows.size }
        println("OVERLAP total=" + total + " dropped=" + dropped.size + " unique=" + (total - dropped.size) +
            " keys=" + dropped.map { it.frame + "#" + it.index })
    }
    return if (failures == 0) 0 else 1
}

private fun toBuffered(im: cococr.RgbImage): BufferedImage {
    val out = BufferedImage(im.width, im.height, BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until im.height) for (x in 0 until im.width) out.setRGB(x, y, im.pixel(x, y))
    return out
}

/** 在原图上用红框标出保留的每行，人工核对裁剪位置。 */
private fun boxesOnOriginal(
    original: BufferedImage,
    box: IntArray,
    strips: List<cococr.RowStrip>,
): BufferedImage {
    val out = BufferedImage(original.width, original.height, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.drawImage(original, 0, 0, null)
    g.color = Color(255, 0, 0)
    g.stroke = BasicStroke(2f)
    g.drawRect(box[0], box[1], box[2] - box[0], box[3] - box[1])
    for (strip in strips) {
        g.drawRect(box[0], strip.top, box[2] - box[0], strip.bottom - strip.top)
        g.drawString((strip.index + 1).toString(), box[0] + 6, strip.top + 18)
    }
    g.dispose()
    return out
}

/** 所有保留条带纵向拼接，左侧留行号，便于一眼看出漏行/重复。 */
private fun montage(files: List<File>): BufferedImage {
    if (files.isEmpty()) return BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB)
    val images = files.map { ImageIO.read(it) }
    val labelW = 60
    val width = images.maxOf { it.width } + labelW
    val height = images.sumOf { it.height + 4 }
    val out = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
    val g = out.createGraphics()
    g.color = Color(200, 200, 200)
    g.fillRect(0, 0, width, height)
    g.font = Font(Font.SANS_SERIF, Font.PLAIN, 20)
    var y = 0
    images.forEachIndexed { index, image ->
        g.drawImage(image, labelW, y, null)
        g.color = Color.BLACK
        g.drawString((index + 1).toString(), 6, y + image.height / 2)
        g.color = Color(120, 120, 120)
        g.drawLine(0, y + image.height + 2, width, y + image.height + 2)
        y += image.height + 4
    }
    g.dispose()
    return out
}