package cococr.jvm

import cococr.CocOcr
import cococr.OcrProvider
import cococr.OcrText
import cococr.StarCnn
import cococr.WarFrame
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** 重复行去重：rank=11 在 shot_03 末行与 shot_04 首行重复，应保留后一帧的完整行。 */
class DedupeRowsTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun path(name: String) = File(root, "real_shots/" + name).let {
        if (it.exists()) it else File(root, "Material/war-1/shots/" + name)
    }

    @Test
    fun duplicateRankKeepsLaterCompleteRow() {
        val p3 = path("shot_1794752300036_03.png")
        val p4 = path("shot_1794752300036_04.png")
        if (!p3.exists() || !p4.exists()) return
        val frames = listOf(
            WarFrame(p3.name, JvmImage.load(p3.absolutePath)),
            WarFrame(p4.name, JvmImage.load(p4.absolutePath)),
        )
        val provider = object : OcrProvider {
            override val id = "fake-row"
            override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")
            override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
                val idx = name.substringAfterLast("#r").toIntOrNull() ?: 1
                val isThird = name.contains("_03.png")
                val rank = if (isThird) 5 + idx else 10 + idx
                val json = """{"rank":"$rank","name":"P$rank","a1_used":true,"a1_target":"1","a1_pct":"100","a2_used":true,"a2_target":"2","a2_pct":"100"}"""
                return OcrText(json, "stop", 200, 0, json.length)
            }
        }
        val res = CocOcr.fullScanRows(
            cnn = StarCnn.fromResource(),
            provider = provider,
            frames = frames,
            roster = emptyList(),
            encodePng = PngEncoderJvm(),
        )
        val row11 = res.merged.first { it.rank == 11 }
        assertEquals("P11", row11.name, "later complete row should win")
        assertEquals(p4.name, row11.source, "source should be shot_04")
    }
}
