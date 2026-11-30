package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RosterRankDedupeTest {

    private fun request(id: String): RosterOcrRequest = RosterOcrRequest(
        id = id,
        kind = RosterRequestKind.NAME_CELL,
        image = BufferedRgbImage(1, 1, intArrayOf(0xFFFFFFFF.toInt())),
    )

    @Test
    fun `按名次连续推断并去重 不写死 50`() {
        val requests = listOf(
            request("f1#0"), request("f1#1"), request("f1#2"), request("f1#3"),
            request("f2#0"), request("f2#1"), request("f2#2"),
        )
        val ranks = listOf(1, 2, 3, 4, 4, 5, 6)
        val result = RosterRankDedupe.select(requests, ranks)

        assertTrue(result.applied)
        assertEquals(6, result.requests.size)
        assertEquals(listOf("f1#0", "f1#1", "f1#2", "f1#3", "f2#1", "f2#2"), result.requests.map { it.id })
    }

    @Test
    fun `名次 OCR 不足一半时不去重`() {
        val requests = (0 until 6).map { request("f#$it") }
        val result = RosterRankDedupe.select(requests, List(6) { null })

        assertFalse(result.applied)
        assertEquals(requests, result.requests)
    }

    @Test
    fun `部分名次缺失时按同帧连续性推断`() {
        val requests = listOf(
            request("f1#0"), request("f1#1"), request("f1#2"), request("f1#3"),
            request("f2#0"), request("f2#1"),
        )
        // f1 应为 10..13，f2 应为 13..14；13 只在 f1 保留一次。
        val ranks = listOf(10, null, 12, null, null, 14)
        val result = RosterRankDedupe.select(requests, ranks)

        assertTrue(result.applied)
        assertEquals(listOf("f1#0", "f1#1", "f1#2", "f1#3", "f2#1"), result.requests.map { it.id })
    }

    @Test
    fun `名次全缺失时保留全部行`() {
        val requests = (0 until 4).map { request("f#$it") }
        val result = RosterRankDedupe.select(requests, listOf(null, null, null, null))

        assertFalse(result.applied)
        assertEquals(4, result.requests.size)
    }

    @Test
    fun `HTML 表格与纯文本都能解析名次`() {
        val html = "<table><tr><td>1.</td><td>2.</td></tr><tr><td>3.</td><td></td></tr></table>"
        assertEquals(listOf(1, 2, 3, null), RosterRankDedupe.parse(html, 4))
        assertEquals(listOf(7, 8, 9), RosterRankDedupe.parse("7 8 9", 3))
    }
}