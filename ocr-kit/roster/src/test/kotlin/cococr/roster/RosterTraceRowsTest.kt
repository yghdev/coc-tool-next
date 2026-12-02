package cococr.roster

import cococr.PngEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 花名册溯源图只含去重后实际入库的行，条带取自合并时保留的那条观测（PRD FR-7.7）。 */
class RosterTraceRowsTest {

    private class FakeEncoder : PngEncoder {
        override fun encode(im: cococr.RgbImage): ByteArray = ByteArray(1) { 1 }
    }

    /** 两帧内容相同（同一批成员上下滚动），OCR 每行返回同一个名字 → 必须合并成一组。 */
    private class SameNameGateway : RosterOcrGateway {
        override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse {
            val row = request.id.substringAfterLast('#').toIntOrNull() ?: 0
            return RosterOcrResponse((row + 1).toString() + ". 同名\n首领")
        }
    }

    private fun frame(name: String): RosterFrame {
        val width = 400
        val height = 1000
        val pixels = IntArray(width * height) { -0x1 }
        for (range in listOf(100..129, 250..279, 400..429, 550..579, 700..729, 850..879)) {
            for (y in range) for (x in 10..25) pixels[y * width + x] = 0xFF2E9E4F.toInt()
        }
        return RosterFrame(name, BufferedRgbImage(width, height, pixels))
    }

    @Test
    fun traceRowsFollowTheRetainedObservation() {
        val prepared = RosterPipelineRunner.prepare(listOf(frame("f1"), frame("f2")), RosterPipeline.NAME_CELL)
        assertTrue(prepared.requests.size >= 6, "请求数: " + prepared.requests.size)
        val result = RosterPipelineRunner.runPrepared(prepared, SameNameGateway(), FakeEncoder())
        // 两帧同内容 → 每行只保留一条；溯源行数必须等于入库行数，不能按请求数出图。
        assertEquals(result.rows.size, result.uploadedRows.size, "溯源行必须与入库行一一对应")
        assertTrue(result.uploadedRows.size < prepared.requests.size, "跨帧重复行应被合并掉")
        // 条带来源必须是一个真实请求 id（帧名#行号），不是拼接串。
        for (trace in result.uploadedRows) {
            assertTrue(trace.source.matches(Regex("[^#,]+#\\d+")), "条带来源应是单个请求 id: " + trace.source)
        }
    }
}
