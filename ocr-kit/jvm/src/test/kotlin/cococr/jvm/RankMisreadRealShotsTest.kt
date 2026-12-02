package cococr.jvm

import cococr.CocOcr
import cococr.OcrProvider
import cococr.OcrText
import cococr.WarFrame
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 真机素材回归：名次读错时不能丢掉真实成员行（PRD FR-7.7）。
 *
 * 这是真机上「长图只有 32 行」的直接复现：旧实现按像素在 OCR 前去重，
 * 把 rank 2/7/16 三条「0 星 · 未使用」的真实行当成重复行删掉。
 *
 * 现行架构先识别、再按名字聚类，名次读错不再能删掉任何一行。
 */
class RankMisreadRealShotsTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun frames(): List<WarFrame> {
        val bundled = File("src/test/fixtures/war")
        val dir = if (bundled.isDirectory) bundled else File(root, "real_shots")
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.name.startsWith("shot_") }!!
            .sortedBy { it.name }
            .map { WarFrame(it.name, JvmImage.load(it.absolutePath)) }
    }

    @Test
    fun misreadRanksKeepEveryRow() {
        val frames = frames()
        if (frames.size < 8) return
        val uploaded = java.util.Collections.synchronizedList(ArrayList<String>())
        val provider = object : OcrProvider {
            override val id = "misread"
            override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")
            override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
                uploaded += name
                val idx = name.substringAfterLast("#r").toIntOrNull() ?: 1
                // 名次读错：偶数位统一报成前一个名次，模拟真机上的名次错读。
                val rank = if (idx % 2 == 0) (idx - 1).coerceAtLeast(1) else idx
                // 名字保持唯一，确保去重只可能因为「名字」发生，不会因名次撞车而合并。
                val json = """{"rank":"$rank","name":"M-${name.replace("#r", "-")}"}"""
                return OcrText(json, "stop", 200, 0, json.length)
            }
        }
        val res = CocOcr.fullScanRows(
                provider = provider,
            frames = frames,
            roster = emptyList(),
            encodePng = PngEncoderJvm(),
        )
        // 名次读错不得让任何一行消失：上传了几条，就应产出几条溯源行。
        // （滚动重叠行在 OCR 前就已剔除，所以上传数 ≤ 裁剪出的 45 条完整行。）
        assertTrue(uploaded.size in 30..45, "上传行数异常：" + uploaded.size)
        assertEquals(uploaded.size, res.uploadedRows.size, "名次错读后成员行数不应减少")
        assertTrue(
            res.uploadedRows.map { it.source }.toSet().size >= 8,
            "名次错读后帧覆盖不应塌缩",
        )
    }
}
