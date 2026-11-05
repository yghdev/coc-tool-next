package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportParseResult
import com.cocwar.next.domain.imports.parse.CsvImportParser
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.roster.RosterBatchParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云端行 → 现有 CSV 契约（PRD 7.4）：必须能被真 [CsvImportParser] / [RosterBatchParser] 接受。
 */
class CloudCsvBuilderTest {

    private fun parseWarCsv(csv: String, type: WarType = WarType.WAR): ImportDraft {
        val result: ImportParseResult = CsvImportParser.parse(csv, type, createdAt = 1_700_000_000_000L)
        assertTrue(
            "CSV 应能被导入解析器接受：${result.issues.map { it.message }}",
            result.draft != null,
        )
        return result.draft!!
    }

    private fun row(
        rank: Int,
        name: String,
        stars: Int = 0,
        attacks: List<CloudAttackRow> = emptyList(),
    ): CloudWarRow = CloudWarRow(rank = rank, name = name, totalStars = stars, attacks = attacks)

    private fun attack(destruction: Int, opponentRank: Int? = null, rawStars: Int? = null) =
        CloudAttackRow(destruction = destruction, opponentRank = opponentRank, rawStars = rawStars)

    // ---------- 部落战 ----------

    @Test
    fun `部落战CSV被现有解析器逐字段接受`() {
        val rows = listOf(
            row(1, "张三", stars = 6, attacks = listOf(attack(100, 1, 3), attack(100, 2, 3))),
            row(2, "李四", stars = 3, attacks = listOf(attack(80, 3, 2))),
        )

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertEquals(WarType.WAR, draft.type)
        assertEquals(2, draft.rows.size)
        assertEquals(listOf(1, 2), draft.rows.map { it.rank })
        assertEquals(listOf("张三", "李四"), draft.rows.map { it.rawName })
        assertEquals(listOf(6, 3), draft.rows.map { it.totalStars })
        assertEquals(2, draft.rows[0].attacks.size)
        assertEquals(100, draft.rows[0].attacks[0].destruction)
        assertEquals(1, draft.rows[0].attacks[0].opponentRank)
        // CSV 列集不含原始攻击星数（PRD 7.4 冻结列序）。
        assertNull(draft.rows[0].attacks[0].rawStars)
    }

    @Test
    fun `缺失进攻槽位补0与空对手`() {
        val rows = listOf(row(1, "张三", stars = 0))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        val attacks = draft.rows.single().attacks
        assertEquals(2, attacks.size)
        assertEquals(0, attacks[0].destruction)
        assertNull(attacks[0].opponentRank)
        assertEquals(0, attacks[1].destruction)
        assertNull(attacks[1].opponentRank)
    }

    @Test
    fun `单刀时第二槽位补0`() {
        val rows = listOf(row(1, "张三", stars = 2, attacks = listOf(attack(60, 5))))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertEquals(60, draft.rows.single().attacks[0].destruction)
        assertEquals(5, draft.rows.single().attacks[0].opponentRank)
        assertEquals(0, draft.rows.single().attacks[1].destruction)
    }

    @Test
    fun `看不清哨兵负一原样进入解析器并计数`() {
        val rows = listOf(row(1, "张三", stars = -1, attacks = listOf(attack(-1, null))))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertEquals(-1, draft.rows.single().totalStars)
        assertEquals(-1, draft.rows.single().attacks[0].destruction)
        assertEquals(2, draft.unclearCellCount)
    }

    @Test
    fun `按rank升序输出避免行序warning`() {
        val rows = listOf(row(2, "乙", stars = 1), row(1, "甲", stars = 2))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertEquals(listOf("甲", "乙"), draft.rows.map { it.rawName })
        assertTrue(draft.warnings.isEmpty())
    }

    @Test
    fun `对手序号null输出为空单元格`() {
        val rows = listOf(row(1, "张三", stars = 1, attacks = listOf(attack(50))))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertNull(draft.rows.single().attacks[0].opponentRank)
    }

    @Test
    fun `名字含逗号与引号时CSV可往返`() {
        val trickyName = "A,B\"C"
        val rows = listOf(row(1, trickyName, stars = 3, attacks = listOf(attack(100))))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.WAR))

        assertEquals(trickyName, draft.rows.single().rawName)
    }

    @Test
    fun `空行列表只输出表头并被解析器拒绝`() {
        val csv = CloudCsvBuilder.warCsv(emptyList(), WarType.WAR)

        assertEquals(CloudCsvBuilder.WAR_HEADER + "\n", csv)
        val result = CsvImportParser.parse(csv, WarType.WAR, createdAt = 1L)
        assertNull(result.draft)
        assertTrue(result.hasErrors)
    }

    // ---------- 联赛 ----------

    @Test
    fun `联赛4列CSV被现有解析器接受`() {
        val rows = listOf(
            row(1, "张三", stars = 3, attacks = listOf(attack(100, 1, 3))),
            row(2, "李四", stars = 1, attacks = listOf(attack(40, 2))),
        )

        val csv = CloudCsvBuilder.warCsv(rows, WarType.LEAGUE)
        assertTrue(csv.startsWith(CloudCsvBuilder.LEAGUE_HEADER))

        val draft = parseWarCsv(csv, WarType.LEAGUE)
        assertEquals(2, draft.rows.size)
        assertEquals(1, draft.rows[0].attacks.size)
        assertEquals(100, draft.rows[0].attacks[0].destruction)
        // 联赛 CSV 只有 4 列：对手序号不在既有契约里。
        assertNull(draft.rows[0].attacks[0].opponentRank)
        assertEquals(1, draft.rows[1].totalStars)
        assertEquals(40, draft.rows[1].attacks[0].destruction)
    }

    @Test
    fun `联赛缺失进攻补0`() {
        val rows = listOf(row(1, "张三", stars = 0))

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.LEAGUE), WarType.LEAGUE)

        assertEquals(1, draft.rows.single().attacks.size)
        assertEquals(0, draft.rows.single().attacks[0].destruction)
    }

    @Test
    fun `联赛即使云端给了两刀也只输出第一刀`() {
        val rows = listOf(
            row(1, "张三", stars = 2, attacks = listOf(attack(100, 1), attack(80, 2))),
        )

        val draft = parseWarCsv(CloudCsvBuilder.warCsv(rows, WarType.LEAGUE), WarType.LEAGUE)

        assertEquals(100, draft.rows.single().attacks.single().destruction)
    }

    // ---------- 花名册 ----------

    @Test
    fun `花名册CSV被RosterBatchParser接受`() {
        val rows = listOf(
            CloudRosterRow("张三", Role.LEADER),
            CloudRosterRow("李四", Role.CO_LEADER),
            CloudRosterRow("王五", Role.ELDER),
            CloudRosterRow("赵六", Role.MEMBER),
        )

        val parsed = RosterBatchParser.parse(CloudCsvBuilder.rosterCsv(rows))

        assertTrue("不应有解析错误：${parsed.errors}", parsed.errors.isEmpty())
        assertTrue(parsed.warnings.isEmpty())
        assertEquals(listOf("张三", "李四", "王五", "赵六"), parsed.entries.map { it.name })
        assertEquals(
            listOf(Role.LEADER, Role.CO_LEADER, Role.ELDER, Role.MEMBER),
            parsed.entries.map { it.role },
        )
    }

    @Test
    fun `空花名册只输出表头且解析为空`() {
        val csv = CloudCsvBuilder.rosterCsv(emptyList())

        assertEquals(CloudCsvBuilder.ROSTER_HEADER + "\n", csv)
        val parsed = RosterBatchParser.parse(csv)
        assertTrue(parsed.entries.isEmpty())
        assertTrue(parsed.warnings.isEmpty())
        assertTrue(parsed.errors.isEmpty())
    }

    @Test
    fun `名字含全角逗号时加引号避免被现有解析器拆列`() {
        val rows = listOf(
            CloudWarRow(
                rank = 1,
                name = "小样，我就这样",
                totalStars = 6,
                attacks = listOf(
                    CloudAttackRow(destruction = 100, opponentRank = 11, rawStars = 3),
                    CloudAttackRow(destruction = 100, opponentRank = 12, rawStars = 3),
                ),
            ),
        )
        val csv = CloudCsvBuilder.warCsv(rows, WarType.WAR)
        assertTrue(csv.contains("\"小样，我就这样\""))
        val parsed = CsvImportParser.parse(csv, WarType.WAR, 1_700_000_000_000L)
        assertTrue("含全角逗号名字必须能被现有解析器接受：${parsed.issues}", parsed.draft != null)
        assertEquals("小样，我就这样", parsed.draft!!.rows.single().rawName)
    }

    @Test
    fun `花名册名字含全角逗号时可被批量解析器还原`() {
        val csv = CloudCsvBuilder.rosterCsv(
            listOf(CloudRosterRow("小样，我就这样", Role.ELDER)),
        )
        assertEquals("名字,职位\n\"小样，我就这样\",长老\n", csv)
        val parsed = RosterBatchParser.parse(csv)
        assertEquals(listOf("小样，我就这样"), parsed.entries.map { it.name })
        assertEquals(listOf(Role.ELDER), parsed.entries.map { it.role })
        assertTrue(parsed.errors.isEmpty())
    }
}
