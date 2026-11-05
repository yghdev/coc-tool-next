package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 月度报告 CSV 格式化（PRD FR-8.5）：标题/汇总/成员三段结构、数字格式、转义与换行。
 */
class MonthlyReportFormatterTest {

    private fun row(
        name: String = "余味",
        role: Role = Role.ELDER,
        participated: Int = 3,
        attacked: Int = 3,
        missed: Int = 0,
        totalStars: Int = 16,
        avgStars: Double = 5.3333,
        threeStarCount: Int = 3,
        threeStarRate: Double = 1.0,
        averageDestruction: Double = 93.5,
        participationRate: Double = 0.75,
    ): MonthlyReportMemberRow = MonthlyReportMemberRow(
        name = name,
        role = role,
        participated = participated,
        attacked = attacked,
        missed = missed,
        totalStars = totalStars,
        avgStars = avgStars,
        threeStarCount = threeStarCount,
        threeStarRate = threeStarRate,
        averageDestruction = averageDestruction,
        participationRate = participationRate,
    )

    private fun report(
        monthLabel: String = "2026年11月",
        typeLabel: String = "部落战",
        eventCount: Int = 3,
        totalStars: Int = 120,
        attackRate: Double = 0.8888,
        threeStarRate: Double = 1.0 / 3.0,
        averageDestruction: Double = 92.4,
        members: List<MonthlyReportMemberRow> = listOf(row()),
    ): MonthlyReport = MonthlyReport(
        monthLabel = monthLabel,
        typeLabel = typeLabel,
        eventCount = eventCount,
        totalStars = totalStars,
        attackRate = attackRate,
        threeStarRate = threeStarRate,
        averageDestruction = averageDestruction,
        memberCount = members.size,
        members = members,
    )

    // ---------- 输出结构 ----------

    @Test
    fun `完整报告输出与示例结构逐行一致`() {
        val output = MonthlyReportFormatter.format(
            report(
                members = listOf(
                    row(
                        name = "余味",
                        role = Role.ELDER,
                        participated = 3,
                        attacked = 3,
                        missed = 0,
                        totalStars = 16,
                        avgStars = 5.3333,
                        threeStarCount = 3,
                        threeStarRate = 1.0,
                        averageDestruction = 93.5,
                        participationRate = 0.75,
                    ),
                ),
            ),
        )

        val expected = buildString {
            appendLine("2026年11月 部落战月度报告")
            appendLine("场次,3")
            appendLine("总星数,120")
            appendLine("进攻率,88.9%")
            appendLine("三星率,33.3%")
            appendLine("场均摧毁率,92.4%")
            appendLine("成员数,1")
            appendLine()
            appendLine("成员名,职位,参战,出刀,空刀,总星数,场均星数,三星次数,三星率,场均摧毁率,参战率")
            appendLine("余味,长老,3,3,0,16,5.33,3,100.0%,93.5%,75.0%")
        }
        assertEquals(expected, output)
    }

    @Test
    fun `成员表头是11列且列序固定`() {
        assertEquals(
            "成员名,职位,参战,出刀,空刀,总星数,场均星数,三星次数,三星率,场均摧毁率,参战率",
            MonthlyReportFormatter.MEMBER_HEADER,
        )
        assertEquals(11, MonthlyReportFormatter.MEMBER_HEADER.split(",").size)
    }

    @Test
    fun `汇总行顺序固定`() {
        val lines = MonthlyReportFormatter.format(report()).trimEnd('\n').lines()

        assertEquals("2026年11月 部落战月度报告", lines[0])
        assertEquals("场次,3", lines[1])
        assertEquals("总星数,120", lines[2])
        assertTrue(lines[3].startsWith("进攻率,"))
        assertTrue(lines[4].startsWith("三星率,"))
        assertTrue(lines[5].startsWith("场均摧毁率,"))
        assertEquals("成员数,1", lines[6])
        assertEquals("", lines[7])
        assertEquals(MonthlyReportFormatter.MEMBER_HEADER, lines[8])
    }

    @Test
    fun `空成员列表仍然输出标题汇总与表头`() {
        val output = MonthlyReportFormatter.format(report(members = emptyList()))

        val expected = buildString {
            appendLine("2026年11月 部落战月度报告")
            appendLine("场次,3")
            appendLine("总星数,120")
            appendLine("进攻率,88.9%")
            appendLine("三星率,33.3%")
            appendLine("场均摧毁率,92.4%")
            appendLine("成员数,0")
            appendLine()
            appendLine("成员名,职位,参战,出刀,空刀,总星数,场均星数,三星次数,三星率,场均摧毁率,参战率")
        }
        assertEquals(expected, output)
    }

    @Test
    fun `LF换行且末尾恰好一个换行`() {
        val output = MonthlyReportFormatter.format(report(members = listOf(row(), row(name = "甲"))))

        assertFalse(output.contains("\r"))
        assertTrue(output.endsWith("\n"))
        assertFalse(output.endsWith("\n\n"))
    }

    // ---------- 数字格式 ----------

    @Test
    fun `百分比保留1位小数并带百分号`() {
        val output = MonthlyReportFormatter.format(
            report(attackRate = 0.875, threeStarRate = 0.0, averageDestruction = 100.0),
        )

        assertTrue(output.contains("进攻率,87.5%"))
        assertTrue(output.contains("三星率,0.0%"))
        assertTrue(output.contains("场均摧毁率,100.0%"))
    }

    @Test
    fun `场均星保留2位小数`() {
        val output = MonthlyReportFormatter.format(
            report(
                members = listOf(
                    row(name = "甲", avgStars = 3.0, missed = 0),
                    row(name = "乙", avgStars = 5.3333, missed = 0),
                ),
            ),
        )

        assertTrue(output.contains("甲,长老,3,3,0,16,3.00,"))
        assertTrue(output.contains("乙,长老,3,3,0,16,5.33,"))
    }

    @Test
    fun `成员行百分比均1位小数`() {
        val output = MonthlyReportFormatter.format(
            report(
                members = listOf(
                    row(
                        name = "甲",
                        threeStarRate = 0.0,
                        averageDestruction = 0.0,
                        participationRate = 1.0,
                    ),
                ),
            ),
        )

        assertTrue(output.contains("甲,长老,3,3,0,16,5.33,3,0.0%,0.0%,100.0%"))
    }

    @Test
    fun `场均摧毁率与参战率来自入参不重算`() {
        val output = MonthlyReportFormatter.format(
            report(
                members = listOf(
                    row(
                        name = "甲",
                        participated = 9,
                        attacked = 4,
                        missed = 5,
                        totalStars = 7,
                        avgStars = 0.7777,
                        threeStarCount = 2,
                        threeStarRate = 0.5,
                        averageDestruction = 12.3,
                        participationRate = 0.4444,
                    ),
                ),
            ),
        )

        assertTrue(output.contains("甲,长老,9,4,5,7,0.78,2,50.0%,12.3%,44.4%"))
    }

    @Test
    fun `数字格式与设备Locale无关`() {
        val originalLocale = Locale.getDefault()
        try {
            val baseline = MonthlyReportFormatter.format(report(members = listOf(row())))
            listOf(Locale.GERMANY, Locale.forLanguageTag("ar-EG")).forEach { locale ->
                Locale.setDefault(locale)
                assertEquals(baseline, MonthlyReportFormatter.format(report(members = listOf(row()))))
            }
        } finally {
            Locale.setDefault(originalLocale)
        }
    }

    // ---------- 职位与转义 ----------

    @Test
    fun `职位输出中文四种`() {
        val output = MonthlyReportFormatter.format(
            report(
                members = listOf(
                    row(name = "甲", role = Role.LEADER),
                    row(name = "乙", role = Role.CO_LEADER),
                    row(name = "丙", role = Role.ELDER),
                    row(name = "丁", role = Role.MEMBER),
                ),
            ),
        )

        assertTrue(output.contains("甲,首领,"))
        assertTrue(output.contains("乙,副首领,"))
        assertTrue(output.contains("丙,长老,"))
        assertTrue(output.contains("丁,成员,"))
    }

    @Test
    fun `成员顺序沿用入参顺序`() {
        val output = MonthlyReportFormatter.format(
            report(members = listOf(row(name = "乙"), row(name = "甲"), row(name = "丙"))),
        )
        val lines = output.trimEnd('\n').lines()
        val memberLines = lines.drop(9)

        assertEquals(3, memberLines.size)
        assertTrue(memberLines[0].startsWith("乙,"))
        assertTrue(memberLines[1].startsWith("甲,"))
        assertTrue(memberLines[2].startsWith("丙,"))
    }

    @Test
    fun `名字含半角逗号时用引号包裹`() {
        val output = MonthlyReportFormatter.format(report(members = listOf(row(name = "张,三"))))

        assertTrue(output.contains("\"张,三\",长老,"))
    }

    @Test
    fun `名字含全角逗号时也用引号包裹`() {
        val output = MonthlyReportFormatter.format(report(members = listOf(row(name = "张，三"))))

        assertTrue(output.contains("\"张，三\",长老,"))
    }

    @Test
    fun `名字含引号时双写转义`() {
        val output = MonthlyReportFormatter.format(report(members = listOf(row(name = "张\"三"))))

        assertTrue(output.contains("\"张\"\"三\",长老,"))
    }

    @Test
    fun `名字含换行时被引号包裹且无CR`() {
        val output = MonthlyReportFormatter.format(report(members = listOf(row(name = "张\n三"))))

        assertTrue(output.contains("\"张\n三\",长老,"))
        assertFalse(output.contains("\r"))
    }

    @Test
    fun `多成员时行数等于固定行加成员数`() {
        val output = MonthlyReportFormatter.format(
            report(members = listOf(row(name = "甲"), row(name = "乙"), row(name = "丙"))),
        )

        // 标题 1 + 汇总 6 + 空行 1 + 表头 1 + 成员 3 = 12 行。
        assertEquals(12, output.trimEnd('\n').lines().size)
    }

    @Test
    fun `联赛类型标签由报告模型给出`() {
        val output = MonthlyReportFormatter.format(report(typeLabel = "联赛"))

        assertTrue(output.startsWith("2026年11月 联赛月度报告\n"))
    }
}
