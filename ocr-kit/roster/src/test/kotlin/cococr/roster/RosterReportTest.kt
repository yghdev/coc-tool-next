package cococr.roster

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class RosterReportTest {

    @Test
    fun `真值对比统计 strict 与归一化`() {
        val truth = File.createTempFile("roster-truth", ".csv").apply {
            writeText("名字,职位\n落霞,长老\n淡定,成员\n", Charsets.UTF_8)
            deleteOnExit()
        }
        val rows = listOf(
            RosterLine(1, "落霞", "长老"),
            RosterLine(2, "淡 定", "成员"),
        )
        val comparison = RosterReport.compare(rows, RosterReport.loadTruth(truth.path))
        assertEquals(2, comparison.truthCount)
        assertEquals(1, comparison.nameStrict)
        assertEquals(2, comparison.nameLoose)
        assertEquals(2, comparison.roleOk)
        assertEquals(1, comparison.diffs.size)
    }
}
