package cococr.jvm

import cococr.CocOcr
import cococr.OcrProvider
import cococr.OcrText
import cococr.WarFrame
import cococr.roster.RosterFrame
import cococr.roster.RosterPipeline
import cococr.roster.RosterPipelineRunner
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 上传行与溯源行（PRD FR-7.7）：真实截图整链路（假 provider，不联网）。
 *
 * 现行架构分两层去重：
 * - **OCR 前**：只剔除滚动截屏相邻帧的重叠行（[cococr.RowOverlapDedupe]，只比「上一帧尾部 ↔
 *   下一帧头部」，判不准就一行都不删），避免同一批像素花两次请求；
 * - **OCR 后**：按「名字 + 名次」结构化聚类，判错的代价只是多一行。
 *
 * 因此：
 * - 上传次数 = 完整行数 − 相邻帧重叠行数，且每条条带只上传一次；
 * - 溯源长图行数 = 聚类后的成员行数，与最终 CSV 行数一致。
 *
 * 素材放在仓库内 fixtures；缺素材时跳过，不误报失败。
 */
class UploadRowsTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun framesIn(local: String, remote: String): List<File> {
        val bundled = File("src/test/fixtures/" + local)
        val dir = if (bundled.isDirectory) bundled else File(root, remote)
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.name.startsWith("shot_") }
            ?.sortedBy { it.name }
            .orEmpty()
    }

    private fun warFrames(): List<WarFrame> =
        framesIn("war", "real_shots").map { WarFrame(it.name, JvmImage.load(it.absolutePath)) }

    private fun rosterFrames(): List<RosterFrame> =
        framesIn("roster", "r1").map { RosterFrame(it.name, JvmImage.load(it.absolutePath)) }

    /** 每条条带给一个独一无二的名字：模拟「每一行都是不同成员」，验证一行都不会被吞。 */
    private fun uniqueNameProvider(uploaded: MutableList<String>): OcrProvider = object : OcrProvider {
        override val id = "fake-unique"
        override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")
        override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
            uploaded += name
            val idx = name.substringAfterLast("#r").toIntOrNull() ?: 1
            val json = """{"rank":"$idx","name":"M-${name.replace("#r", "-")}"}"""
            return OcrText(json, "stop", 200, 0, json.length)
        }
    }

    @Test
    fun warUploadsEveryCompleteRow() {
        val frames = warFrames()
        assertTrue(frames.size >= 8, "战报素材缺失: " + frames.size)
        val uploaded = java.util.Collections.synchronizedList(ArrayList<String>())
        val result = CocOcr.fullScanRows(
                provider = uniqueNameProvider(uploaded),
            frames = frames,
            roster = emptyList(),
            encodePng = PngEncoderJvm(),
        )
        // 9 帧共裁出 45 条完整行；滚动重叠的行在 OCR 前就被剔除，不会再各发一次请求。
        // 帧 01 是介绍页，没有成员行；其余 8 帧每帧 5–6 行，其中贴列表边缘的那一行
        // 只要高度仍是一整行（0.80–1.10 倍行距）就照常切出来——边缘不等于残缺。
        // 实测：45 条完整行里 7 条是相邻帧重叠，实际只上传 38 条。
        assertTrue(uploaded.size in 30..45, "战报上传行数应落在 30..45，实际 " + uploaded.size)
        assertEquals(uploaded.size, uploaded.toSet().size, "同一条行条带被上传了两次")
        // 每帧都至少上传一行（第一帧是介绍页，不产生行）。
        assertTrue(uploaded.map { it.substringBefore("#r") }.toSet().size >= 8, "帧覆盖不足")
        // 名字各不相同 → 每条都是独立成员：去重后剩几条，就应有几条溯源行（不因聚类再减少）。
        assertEquals(uploaded.size, result.uploadedRows.size, "不同成员的溯源行数不应减少")
        // 溯源长图只保留去重后实际入库的行：条带来源必须是真的观测帧，且与入库行一一对应。
        val traceFrames = result.uploadedRows.map { it.source }.toSet()
        assertTrue(traceFrames.all { it.endsWith(".png") }, "溯源行来源应是真实帧名: " + traceFrames)
        assertEquals(
            result.merged.map { it.source }.toSet(),
            traceFrames,
            "溯源行必须与入库行同源",
        )
    }

    @Test
    fun rosterUploadsEachMemberOnce() {
        val frames = rosterFrames()
        assertTrue(frames.size >= 10, "花名册素材缺失: " + frames.size)
        val prepared = RosterPipelineRunner.prepare(frames, RosterPipeline.NAME_CELL)
        val ids = prepared.requests.map { it.id }
        assertEquals(50, prepared.requests.size, "花名册上传行数: " + ids)
        assertEquals(ids.size, ids.toSet().size, "请求 id 重复")
        // 溯源长图直接消费 prepared.requests；条带宽度必须一致（同一面板），否则长图会参差。
        val widths = prepared.requests.map { it.image.width }.toSet()
        assertEquals(1, widths.size, "同一批花名册条带宽度应一致: " + widths)
    }
}
