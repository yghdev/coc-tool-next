package cococr.jvm

import cococr.CocOcr
import cococr.OcrProvider
import cococr.OcrText
import cococr.StarCnn
import cococr.WarFrame
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 按行切块整链路（假 provider，不联网）：6 行帧应产出 6 行，字段缺失也保留。 */
class FullScanRowsTest {
    private val root = System.getenv("OCR_TEST_ROOT") ?: "E:/projects/OCR"

    private fun framePath(): File? {
        val candidates = listOf(
            File(root, "real_shots/Screenshot_20261104_212559_com.tencent.tmgp.supercell.clashofclans.jpg"),
            File(root, "Material/war-1/shots/Screenshot_20261104_212559_com.tencent.tmgp.supercell.clashofclans.jpg"),
        )
        return candidates.firstOrNull { it.exists() }
    }

    @Test
    fun keepsRowsEvenWhenFieldsMissing() {
        val path = framePath() ?: return
        val image = JvmImage.load(path.absolutePath)
        val provider = object : OcrProvider {
            override val id = "fake-row"
            override fun recognize(png: ByteArray, name: String): OcrText =
                recognize(png, name, "")
            override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
                val rank = name.substringAfterLast("#r").toIntOrNull() ?: 1
                // 第 2 行故意缺名字与进攻字段，验证不丢行。
                val json = if (rank == 2) {
                    """{"rank":"2","name":null,"a1_used":true,"a1_pct":null,"a2_used":false}"""
                } else {
                    """{"rank":"$rank","name":"玩家$rank","a1_used":true,"a1_target":"$rank","a1_pct":"100","a2_used":true,"a2_target":"$rank","a2_pct":"90"}"""
                }
                return OcrText(json, "stop", 200, 0, json.length)
            }
        }
        val res = CocOcr.fullScanRows(
            cnn = StarCnn.fromResource(),
            provider = provider,
            frames = listOf(WarFrame(path.name, image)),
            roster = emptyList(),
            encodePng = PngEncoderJvm(),
        )
        assertEquals(6, res.rows.size, "row count")
        assertEquals("玩家1", res.rows[0][0])
        assertEquals("100", res.rows[0][3])
        assertEquals("", res.rows[1][0], "missing name row must stay")
        assertEquals("-1", res.rows[1][3], "missing pct stays -1")
        assertTrue(res.rows[1][1] == "2")
    }
}
