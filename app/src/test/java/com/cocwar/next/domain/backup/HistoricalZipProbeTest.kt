package com.cocwar.next.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 历史备份（formatVersion 3 / schemaVersion 4，旧 web 端导出）迁移回归。
 *
 * 用**真实的历史备份**做夹具：`historical_v3.zip`（59 场 / 2121 成员 / 49 花名册，
 * 导出于 2026-11-06）。它覆盖了两类历史缺陷：
 * 1. 联赛轮次被旧格式转换写错（2026-07 六场存成 4,5,6,0,5,0，正确是按创建时间的 1..6）；
 * 2. 4 场的场内排名跳号/重复。
 */
class HistoricalZipProbeTest {

    private val content: BackupContent by lazy {
        val bytes = requireNotNull(javaClass.classLoader!!.getResourceAsStream("historical_v3.zip")) {
            "缺少历史备份夹具 historical_v3.zip"
        }.readBytes()
        val outcome = BackupReader.read(bytes.inputStream())
        assertTrue("历史备份应当能读入，实际 $outcome", outcome is BackupParseOutcome.Success)
        (outcome as BackupParseOutcome.Success).content
    }

    @Test
    fun `reads all three tables`() {
        assertEquals(59, content.events.size)
        assertEquals(2121, content.members.size)
        assertEquals(49, content.roster.size)
    }

    @Test
    fun `warns about a newer format version but still imports`() {
        assertTrue(
            "formatVersion=3 高于当前支持版本，必须给显著提示",
            content.formatVersionWarning?.contains("formatVersion=3") == true,
        )
    }

    @Test
    fun `july league rounds are restored to creation order`() {
        // 用户确认的正确数据：按创建时间 1260714..1260713 依次为第 1..6 场
        val july = content.events
            .filter { it.eventName in JULY_LEAGUE_NAMES }
            .sortedBy { it.createdAt }
            .map { it.eventName to it.round }

        assertEquals(JULY_LEAGUE_NAMES.mapIndexed { i, n -> n to i + 1 }, july)
    }

    @Test
    fun `repairs are reported instead of silently applied`() {
        val rounds = content.repairs.filter { it.kind == RepairKind.LEAGUE_ROUND }
        val ranks = content.repairs.filter { it.kind == RepairKind.MEMBER_RANK }

        // 六场里 1260712 原值 5 恰好等于期望值，因此实际改动 5 处
        assertEquals(5, rounds.size)
        assertEquals("4 场排名跳号/重复需重排", 4, ranks.size)
        assertTrue(rounds.first().detail.contains("1260"))
    }

    @Test
    fun `member ranks are contiguous after normalization`() {
        content.members.groupBy { it.eventKey }.forEach { (eventKey, rows) ->
            assertEquals(
                "事件 $eventKey 排名应为 1..N",
                (1..rows.size).toList(),
                rows.map { it.rank }.sorted(),
            )
        }
    }

    private companion object {
        /** 2026-07 的六场联赛（创建时间顺序即正确轮次顺序）。 */
        val JULY_LEAGUE_NAMES = listOf(
            "1260714", "1260715", "1260716", "1260711", "1260712", "1260713",
        )
    }
}
