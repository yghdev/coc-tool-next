package com.cocwar.next.domain.imports.parse

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportIssueSeverity
import com.cocwar.next.domain.imports.ImportParseResult
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CSV 解析：`-1` 哨兵、数值体检、行序与失败路径（PRD FR-1.2 / 1.3 / 1.4 / 1.6 / 6.8）。
 *
 * 关键行为：
 * - `-1` 只表示「看不清」，星数 / 摧毁率保留哨兵，对手序号转 null，并计入 unclearCellCount；
 * - 越界值夹到合法边界并给 WARNING（不阻断），负数且不是 -1 归零 / 未记录；
 * - 任何坏行 ⇒ 整体失败、draft 为 null，绝不产出半份数据；
 * - rank 一律按行序 1..N。
 */
class CsvImportParserValidationTest {

    private companion object {
        const val CREATED_AT: Long = 1_764_000_000_000L
        const val HEADER = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    }

    private fun parse(csv: String, type: WarType = WarType.WAR): ImportParseResult =
        CsvImportParser.parse(csv, type, CREATED_AT)

    private fun draft(csv: String): ImportDraft {
        val result = parse(csv)
        assertFalse("解析不应失败：${result.issues}", result.hasErrors)
        assertNotNull(result.draft)
        return result.draft!!
    }

    private fun assertError(result: ImportParseResult, keyword: String) {
        assertNull("失败时不得产出半份数据", result.draft)
        assertTrue("失败必须有 ERROR", result.hasErrors)
        assertTrue(
            "ERROR 文案应包含「$keyword」，实际：${result.issues}",
            result.issues.filter { it.severity == ImportIssueSeverity.ERROR }.any { keyword in it.message },
        )
    }

    // ------------------------------------------------------------------
    // -1 「看不清」哨兵（PRD FR-1.4）
    // ------------------------------------------------------------------

    @Test
    fun `星数-1保留为草稿标记并计入看不清`() {
        val result = draft("$HEADER\n张三,1,-1,100,80,1,2")

        assertEquals(-1, result.rows.single().totalStars)
        assertEquals(1, result.unclearCellCount)
    }

    @Test
    fun `摧毁率-1保留为草稿标记并计入看不清`() {
        val result = draft("$HEADER\n张三,1,3,-1,80,1,2")

        assertEquals(-1, result.rows.single().attacks[0].destruction)
        assertEquals(1, result.unclearCellCount)
    }

    @Test
    fun `对手序号-1转为null未记录并计入看不清`() {
        val result = draft("$HEADER\n张三,1,3,100,80,-1,-1")

        assertNull(result.rows.single().attacks[0].opponentRank)
        assertNull(result.rows.single().attacks[1].opponentRank)
        assertEquals(2, result.unclearCellCount)
    }

    @Test
    fun `三处-1 计数为3 且草稿仍保留哨兵值`() {
        val result = draft("$HEADER\n张三,1,-1,100,-1,-1,2")

        val row = result.rows.single()
        assertEquals(3, result.unclearCellCount)
        assertEquals(-1, row.totalStars)
        assertEquals(100, row.attacks[0].destruction)
        assertEquals(-1, row.attacks[1].destruction)
        assertNull(row.attacks[0].opponentRank)
        assertEquals(2, row.attacks[1].opponentRank)
    }

    // ------------------------------------------------------------------
    // 数值体检：越界 WARNING + 夹到合法边界（PRD FR-1.2）
    // ------------------------------------------------------------------

    @Test
    fun `越界值夹到合法边界并给出WARNING`() {
        val result = draft("$HEADER\n张三,1,9,120,80,60,2")

        val row = result.rows.single()
        assertEquals("星数 >6 夹到 6", 6, row.totalStars)
        assertEquals("摧毁率 >100 夹到 100", 100, row.attacks[0].destruction)
        assertEquals("对手序号 >50 夹到 50", 50, row.attacks[0].opponentRank)
        assertEquals(3, result.warnings.size)
        assertTrue(result.warnings.any { "总星数 9" in it && "按 6" in it })
        assertTrue(result.warnings.any { "120" in it && "按 100" in it })
        assertTrue(result.warnings.any { "60" in it && "按 50" in it })
    }

    @Test
    fun `负数且不是-1 归零或未记录并给出WARNING 不计入看不清`() {
        val result = draft("$HEADER\n张三,1,-3,-5,-7,-2,-4")

        val row = result.rows.single()
        assertEquals(0, row.totalStars)
        assertEquals(0, row.attacks[0].destruction)
        assertEquals(0, row.attacks[1].destruction)
        assertNull(row.attacks[0].opponentRank)
        assertNull(row.attacks[1].opponentRank)
        assertEquals("负数不是「看不清」哨兵", 0, result.unclearCellCount)
        assertEquals(5, result.warnings.size)
    }

    @Test
    fun `干净的CSV不产生WARNING`() {
        assertTrue(draft("$HEADER\n张三,1,3,100,80,1,2").warnings.isEmpty())
    }

    // ------------------------------------------------------------------
    // 行序 rank 1..N（PRD FR-1.6）
    // ------------------------------------------------------------------

    @Test
    fun `排名列与行序不一致只给WARNING 草稿按行序1到N`() {
        val result = draft(
            "$HEADER\n" +
                "张三,3,3,100,80,1,2\n" +
                "李四,1,2,90,70,2,1\n" +
                "王五,2,1,80,60,3,1",
        )

        assertEquals(listOf(1, 2, 3), result.rows.map { it.rank })
        assertEquals(listOf("张三", "李四", "王五"), result.rows.map { it.rawName })
        assertEquals(3, result.warnings.size)
        assertTrue(result.warnings.any { "排名列 3" in it })
    }

    @Test
    fun `排名列相同也按行序重排为1到N`() {
        val result = draft("$HEADER\n张三,1,3,100,80,1,2\n李四,1,2,90,70,2,1")

        assertEquals(listOf(1, 2), result.rows.map { it.rank })
        assertEquals(1, result.warnings.size)
    }

    // ------------------------------------------------------------------
    // 失败路径：不产出半份数据
    // ------------------------------------------------------------------

    @Test
    fun `空输入 返回ERROR且不抛异常`() {
        val result = parse("")

        assertError(result, "CSV 内容为空")
        assertTrue(result.issues.isNotEmpty())
    }

    @Test
    fun `只有空白与围栏 视为空输入`() {
        assertError(parse("```\n\n   \n```"), "CSV 内容为空")
    }

    @Test
    fun `只有表头没有数据 返回ERROR`() {
        assertError(parse("$HEADER\n"), "未找到有效数据行")
    }

    @Test
    fun `坏行 摧毁率非整数 整体失败并给出行号`() {
        val result = parse("$HEADER\n张三,1,3,abc,80,1,2")

        assertError(result, "第 4 列（进攻1摧毁率）不是整数")
        assertEquals(
            "坏行号应指向原始输入行（表头是第 1 行）",
            2,
            result.issues.first { it.severity == ImportIssueSeverity.ERROR }.rowNumber,
        )
    }

    @Test
    fun `空成员名 整体失败`() {
        assertError(parse("$HEADER\n,1,3,100,80,1,2"), "成员名为空")
    }

    @Test
    fun `列数超过7 整体失败`() {
        assertError(parse("$HEADER\n张三,1,3,100,80,1,2,9"), "列数 8")
    }

    @Test
    fun `数据行中列数不足4 整体失败`() {
        assertError(parse("$HEADER\n张三,1,3,100,80,1,2\n李四,2,3"), "列数 3")
    }

    @Test
    fun `失败时不产出任何成员数据`() {
        assertNull(parse("$HEADER\n张三,1,3,100,80,1,2\n李四,2,3").draft)
    }
}
