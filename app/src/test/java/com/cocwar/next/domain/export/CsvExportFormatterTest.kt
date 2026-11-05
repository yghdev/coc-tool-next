package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 11 列 CSV 导出（PRD FR-8.4 / FR-3.6）：排序、中文标签、固定 UTC+8、转义与换行。
 */
class CsvExportFormatterTest {

    private fun epoch(text: String): Long =
        OffsetDateTime.parse(text).toInstant().toEpochMilli()

    private fun attack(destruction: Int, opponentRank: Int? = null): CsvExportAttack =
        CsvExportAttack(destruction = destruction, opponentRank = opponentRank)

    private fun member(
        rank: Int,
        name: String = "成员$rank",
        role: Role = Role.MEMBER,
        totalStars: Int = 0,
        attacks: List<CsvExportAttack> = emptyList(),
    ): CsvExportMember = CsvExportMember(
        rank = rank,
        name = name,
        role = role,
        totalStars = totalStars,
        attacks = attacks,
    )

    private fun event(
        id: String = "event-1",
        name: String = "0260901",
        type: WarType = WarType.WAR,
        createdAt: Long = epoch("2026-11-01T00:00:00+08:00"),
        members: List<CsvExportMember> = listOf(member(1)),
    ): CsvExportEvent = CsvExportEvent(
        id = id,
        name = name,
        type = type,
        createdAt = createdAt,
        members = members,
    )

    // ---------- 表头与基本结构 ----------

    @Test
    fun `表头是冻结的11列`() {
        assertEquals(
            "事件名称,类型,时间,成员名,排名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号",
            CsvExportFormatter.HEADER,
        )
        assertEquals(11, CsvExportFormatter.HEADER.split(",").size)
    }

    @Test
    fun `全量导出输出表头数据行与末尾换行`() {
        val output = CsvExportFormatter.format(
            listOf(
                event(
                    members = listOf(
                        member(1, "张三", Role.LEADER, totalStars = 6, attacks = listOf(attack(100, 1), attack(100, 2))),
                        member(2, "李四", Role.MEMBER, totalStars = 3, attacks = listOf(attack(80))),
                    ),
                ),
            ),
        )

        val expected = buildString {
            appendLine(CsvExportFormatter.HEADER)
            appendLine("0260901,部落战,2026-11-01 00:00,张三,1,首领,6,100,100,1,2")
            appendLine("0260901,部落战,2026-11-01 00:00,李四,2,成员,3,80,0,,")
        }
        assertEquals(expected, output)
        assertEquals('\n', output.last())
        assertFalse(output.contains("\r"))
        assertTrue(output.lines().first() == CsvExportFormatter.HEADER)
    }

    @Test
    fun `空事件列表只输出表头与末尾换行`() {
        assertEquals(CsvExportFormatter.HEADER + "\n", CsvExportFormatter.format(emptyList()))
    }

    @Test
    fun `单场导出与全量导出的表头和数据列一致`() {
        val item = event(
            members = listOf(member(1, "张三", Role.ELDER, totalStars = 2, attacks = listOf(attack(60, 9)))),
        )

        assertEquals(CsvExportFormatter.format(listOf(item)), CsvExportFormatter.formatSingle(item))
    }

    @Test
    fun `单场导出只包含该场成员且按rank升序`() {
        val output = CsvExportFormatter.formatSingle(
            event(
                members = listOf(
                    member(3, "丙"),
                    member(1, "甲"),
                    member(2, "乙"),
                ),
            ),
        )

        val lines = output.trimEnd('\n').lines()
        assertEquals(4, lines.size)
        assertTrue(lines[1].contains(",甲,1,"))
        assertTrue(lines[2].contains(",乙,2,"))
        assertTrue(lines[3].contains(",丙,3,"))
    }

    // ---------- 中文标签与排序 ----------

    @Test
    fun `类型输出中文 部落战与联赛`() {
        val warOutput = CsvExportFormatter.formatSingle(event(type = WarType.WAR))
        val leagueOutput = CsvExportFormatter.formatSingle(
            event(id = "league-1", name = "1260901", type = WarType.LEAGUE),
        )

        assertTrue(warOutput.contains(",部落战,"))
        assertTrue(leagueOutput.contains(",联赛,"))
    }

    @Test
    fun `职位输出中文四种`() {
        val output = CsvExportFormatter.format(
            listOf(
                event(
                    members = listOf(
                        member(1, "甲", Role.LEADER),
                        member(2, "乙", Role.CO_LEADER),
                        member(3, "丙", Role.ELDER),
                        member(4, "丁", Role.MEMBER),
                    ),
                ),
            ),
        )

        assertTrue(output.contains(",甲,1,首领,"))
        assertTrue(output.contains(",乙,2,副首领,"))
        assertTrue(output.contains(",丙,3,长老,"))
        assertTrue(output.contains(",丁,4,成员,"))
    }

    @Test
    fun `事件按createdAt升序 createdAt相同按id升序`() {
        val earlier = epoch("2026-09-01T00:00:00+08:00")
        val later = epoch("2026-10-01T00:00:00+08:00")
        val output = CsvExportFormatter.format(
            listOf(
                event(id = "b", name = "大", createdAt = later),
                event(id = "z", name = "同时间B", createdAt = earlier),
                event(id = "a", name = "同时间A", createdAt = earlier),
            ),
        )

        val eventNames = output.trimEnd('\n').lines().drop(1).map { it.split(",")[0] }
        assertEquals(listOf("同时间A", "同时间B", "大"), eventNames)
    }

    @Test
    fun `成员按rank升序`() {
        val output = CsvExportFormatter.formatSingle(
            event(members = listOf(member(2, "乙"), member(1, "甲"))),
        )

        val names = output.trimEnd('\n').lines().drop(1).map { it.split(",")[3] }
        assertEquals(listOf("甲", "乙"), names)
    }

    // ---------- 时间：固定 UTC+8，不读设备时区 ----------

    @Test
    fun `时间格式为yyyy-MM-dd HH-mm 且按东八区`() {
        val output = CsvExportFormatter.formatSingle(
            event(createdAt = epoch("2026-11-01T00:00:00+08:00")),
        )

        assertTrue(output.contains(",2026-11-01 00:00,"))
    }

    @Test
    fun `十月最后一毫秒按东八区截断到分钟`() {
        val output = CsvExportFormatter.formatSingle(
            event(createdAt = epoch("2026-10-31T23:59:59.999+08:00")),
        )

        assertTrue(output.contains(",2026-10-31 23:59,"))
    }

    @Test
    fun `设备时区改为UTC减8和UTC加14后输出不变`() {
        val createdAt = epoch("2026-11-01T00:00:00+08:00")
        val originalTimeZone = TimeZone.getDefault()
        try {
            val baseline = CsvExportFormatter.formatSingle(event(createdAt = createdAt))
            listOf("GMT-08:00", "GMT+14:00").forEach { zoneId ->
                TimeZone.setDefault(TimeZone.getTimeZone(zoneId))
                assertEquals(baseline, CsvExportFormatter.formatSingle(event(createdAt = createdAt)))
            }
        } finally {
            TimeZone.setDefault(originalTimeZone)
        }
    }

    @Test
    fun `显式时区参数生效 用于测试与特殊场景`() {
        val createdAt = epoch("2026-11-01T00:00:00+08:00")

        val utcOutput = CsvExportFormatter.formatSingle(event(createdAt = createdAt), ZoneId.of("UTC"))

        assertTrue(utcOutput.contains(",2026-10-31 16:00,"))
    }

    @Test
    fun `设备Locale变化不影响时间与数字格式`() {
        val createdAt = epoch("2026-11-01T00:00:00+08:00")
        val originalLocale = Locale.getDefault()
        try {
            val baseline = CsvExportFormatter.formatSingle(event(createdAt = createdAt))
            listOf(Locale.GERMANY, Locale.forLanguageTag("ar-EG")).forEach { locale ->
                Locale.setDefault(locale)
                assertEquals(baseline, CsvExportFormatter.formatSingle(event(createdAt = createdAt)))
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // ---------- 星数与进攻槽位 ----------

    @Test
    fun `总星数直接使用totalStars 不用逐刀星数相加`() {
        val output = CsvExportFormatter.formatSingle(
            event(members = listOf(member(1, totalStars = 1, attacks = listOf(attack(100), attack(100))))),
        )

        // 总星数列必须是 1（有效贡献），不是两刀 100 推出来的值。
        assertTrue(output.contains(",成员1,1,成员,1,100,100,,"))
    }

    @Test
    fun `空进攻槽补0与空对手`() {
        val output = CsvExportFormatter.formatSingle(
            event(members = listOf(member(1, totalStars = 0))),
        )

        assertTrue(output.contains(",成员1,1,成员,0,0,0,,"))
    }

    @Test
    fun `联赛单刀第二槽位也补0`() {
        val output = CsvExportFormatter.formatSingle(
            event(
                id = "league-1",
                name = "1260901",
                type = WarType.LEAGUE,
                members = listOf(member(1, "张三", Role.MEMBER, totalStars = 3, attacks = listOf(attack(100, 22)))),
            ),
        )

        assertTrue(output.contains(",张三,1,成员,3,100,0,22,"))
    }

    @Test
    fun `看不清负一原样输出`() {
        val output = CsvExportFormatter.formatSingle(
            event(members = listOf(member(1, totalStars = -1, attacks = listOf(attack(-1, null), attack(-1))))),
        )

        assertTrue(output.contains(",成员1,1,成员,-1,-1,-1,,"))
    }

    @Test
    fun `对手序号null输出空单元格`() {
        val output = CsvExportFormatter.formatSingle(
            event(members = listOf(member(1, totalStars = 1, attacks = listOf(attack(50, null), attack(60, null))))),
        )

        assertTrue(output.endsWith(",50,60,,\n"))
    }

    // ---------- RFC4180 转义 ----------

    @Test
    fun `名字含半角逗号时用引号包裹`() {
        val output = CsvExportFormatter.formatSingle(event(members = listOf(member(1, "张,三"))))

        assertTrue(output.contains(",\"张,三\",1,"))
    }

    @Test
    fun `名字含全角逗号时也用引号包裹`() {
        val output = CsvExportFormatter.formatSingle(event(members = listOf(member(1, "张，三"))))

        assertTrue(output.contains(",\"张，三\",1,"))
    }

    @Test
    fun `名字含引号时双写转义`() {
        val output = CsvExportFormatter.formatSingle(event(members = listOf(member(1, "张\"三"))))

        assertTrue(output.contains(",\"张\"\"三\",1,"))
    }

    @Test
    fun `名字含换行时被引号包裹且不产生CR`() {
        val output = CsvExportFormatter.formatSingle(event(members = listOf(member(1, "张\n三"))))

        assertTrue(output.contains(",\"张\n三\",1,"))
        assertFalse(output.contains("\r"))
    }

    @Test
    fun `事件名含逗号时首列被转义`() {
        val output = CsvExportFormatter.formatSingle(event(name = "026,0901"))

        assertTrue(output.lines()[1].startsWith("\"026,0901\",部落战,"))
    }
}
