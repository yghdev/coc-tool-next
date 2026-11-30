package cococr.roster

import cococr.PngEncoder
import kotlin.test.Test
import kotlin.test.assertEquals

class RosterPipelineTest {

    private class FakeEncoder : PngEncoder {
        override fun encode(im: cococr.RgbImage): ByteArray = ByteArray(1) { 1 }
    }

    private class FakeGateway : RosterOcrGateway {
        var requests = 0
        override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse {
            requests++
            val row = request.id.substringAfterLast('#').toIntOrNull() ?: 0
            return RosterOcrResponse((row + 1).toString() + ". 甲" + row + "\n首领")
        }
    }

    @Test
    fun `B 路线每个格子一次请求并合并`() {
        val width = 400
        val height = 1000
        val pixels = IntArray(width * height) { -0x1 }
        for (range in listOf(100..129, 250..279, 400..429, 550..579, 700..729, 850..879)) {
            for (y in range) for (x in 10..25) pixels[y * width + x] = 0xFF2E9E4F.toInt()
        }
        val frame = RosterFrame("f1", BufferedRgbImage(width, height, pixels))
        val prepared = RosterPipelineRunner.prepare(listOf(frame), RosterPipeline.NAME_CELL)
        assertEquals(6, prepared.requests.size)
        val result = RosterPipelineRunner.runPrepared(prepared, FakeGateway(), FakeEncoder())
        assertEquals(6, result.rows.size)
    }
}