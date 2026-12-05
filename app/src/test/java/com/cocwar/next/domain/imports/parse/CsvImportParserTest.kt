package com.cocwar.next.domain.imports.parse

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportParseResult
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CSV 解析：格式兼容、清障、列序守卫、事件类型槽位（PRD FR-1.2 / 1.3 / 7.4 / 7.5）。
 *
 * 「-1」哨兵、数值体检、行序与失败路径见 `CsvImportParserValidationTest`。
 * 期望值全部来自 PRD 明文规则与冻结契约，不来自历史实现。
 */
class CsvImportParserTest {

    private companion object {
        const val CREATED_AT: Long = 1_764_000_000_000L
        const val HEADER = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    }

    private fun parse(
        csv: String,
        type: WarType = WarType.WAR,
        createdAt: Long = CREATED_AT,
    ): ImportParseResult = CsvImportParser.parse(csv, type, createdAt)

    private fun draft(csv: String, type: WarType = WarType.WAR): ImportDraft {
        val result = parse(csv, type)
        assertFalse("解析不应失败：${result.issues}", result.hasErrors)
        assertNotNull("成功解析必须产出草稿", result.draft)
        return result.draft!!
    }

    private fun assertRejected(result: ImportParseResult, keyword: String) {
        assertNull("失败时不得产出半份数据", result.draft)
        assertTrue("失败必须有 ERROR", result.hasErrors)
        assertTrue(
            "ERROR 文案应包含「$keyword」，实际：${result.issues}",
            result.issues.filter { it.severity == com.cocwar.next.domain.imports.ImportIssueSeverity.ERROR }
                .any { keyword in it.message },
        )
    }

    // ------------------------------------------------------------------
    // 列数兼容（PRD 7.4）
    // ------------------------------------------------------------------

    @Test
    fun `标准7列 解析出完整双刀与对手序号`() {
        val result = draft(
            """
            $HEADER
            张三,1,3,100,80,1,2
            李四,2,2,95,0,2,3
            """.trimIndent(),
        )

        assertEquals(WarType.WAR, result.type)
        assertEquals(CREATED_AT, result.createdAt)
        assertEquals(listOf(1, 2), result.rows.map { it.rank })
        assertEquals(listOf("张三", "李四"), result.rows.map { it.rawName })
        assertEquals(listOf(3, 2), result.rows.map { it.totalStars })

        val first = result.rows[0]
        assertEquals(2, first.attacks.size)
        assertEquals(1, first.attacks[0].order)
        assertEquals(100, first.attacks[0].destruction)
        assertEquals(1, first.attacks[0].opponentRank)
        assertEquals(2, first.attacks[1].order)
        assertEquals(80, first.attacks[1].destruction)
        assertEquals(2, first.attacks[1].opponentRank)
        assertNull("CSV 通道拿不到原始星数", first.attacks[1].rawStars)
        assertEquals(0, result.unclearCellCount)
    }

    @Test
    fun `4列老格式 对手序号为null 部落战补第二槽位占位`() {
        val result = draft("$HEADER\n张三,1,3,100")

        val attacks = result.rows.single().attacks
        assertEquals(2, attacks.size)
        assertEquals(100, attacks[0].destruction)
        assertNull(attacks[0].opponentRank)
        assertEquals(2, attacks[1].order)
        assertEquals("缺失槽位补 destruction = 0 占位", 0, attacks[1].destruction)
        assertNull(attacks[1].opponentRank)
    }

    @Test
    fun `5列格式 双刀都有 对手序号全部未记录`() {
        val result = draft("$HEADER\n张三,1,3,100,80")

        val attacks = result.rows.single().attacks
        assertEquals(listOf(100, 80), attacks.map { it.destruction })
        assertEquals(listOf(null, null), attacks.map { it.opponentRank })
    }

    @Test
    fun `对手序号为0时静默按未记录处理不产生异常提示`() {
        val result = draft("$HEADER\n张三,1,3,100,80,0,0")

        val attacks = result.rows.single().attacks
        assertEquals(listOf(null, null), attacks.map { it.opponentRank })
        assertTrue("0 是未记录对手，不应产生 warning", result.warnings.none { it.contains("对手序号") })
        assertEquals(0, result.unclearCellCount)
    }

    @Test
    fun `7列格式 第二槽位对手序号写入`() {
        val result = draft("$HEADER\n张三,1,3,100,80,7,9")

        val attacks = result.rows.single().attacks
        assertEquals(7, attacks[0].opponentRank)
        assertEquals(9, attacks[1].opponentRank)
    }

    @Test
    fun `带引号且名字含逗号 按RFC4180保留原样`() {
        val result = draft("$HEADER\n\"余味, 小号\",1,3,100,80,1,2")

        assertEquals("余味, 小号", result.rows.single().rawName)
    }

    // ------------------------------------------------------------------
    // 解析前清障（PRD FR-1.2）
    // ------------------------------------------------------------------

    @Test
    fun `BOM与Markdown围栏被剥除`() {
        val result = draft("\uFEFF```csv\n$HEADER\n张三,1,3,100,80,1,2\n```")

        assertEquals("张三", result.rows.single().rawName)
    }

    @Test
    fun `行首序号被剥除 名字不被污染`() {
        val result = draft("$HEADER\n1. 张三,1,3,100,80,1,2\n2、李四,2,2,90,70,2,1")

        assertEquals(listOf("张三", "李四"), result.rows.map { it.rawName })
    }

    @Test
    fun `表头关键词行被跳过`() {
        val result = draft("$HEADER\n张三,1,3,100,80,1,2")

        assertEquals(1, result.rows.size)
        assertEquals("张三", result.rows.single().rawName)
    }

    @Test
    fun `首行除第一列外无数值 视为表头跳过`() {
        val result = draft("队员,位次,星,刀1,刀2,目标1,目标2\n张三,1,3,100,80,1,2")

        assertEquals(1, result.rows.size)
        assertEquals("张三", result.rows.single().rawName)
    }

    @Test
    fun `前置解释行被跳过 不当作数据`() {
        val result = draft(
            """
            以下是本场战报，请直接复制粘贴：
            说明：共 2 个成员
            $HEADER
            张三,1,3,100,80,1,2
            """.trimIndent(),
        )

        assertEquals(1, result.rows.size)
        assertEquals("张三", result.rows.single().rawName)
    }

    @Test
    fun `表格分隔行被跳过`() {
        val result = draft("|---|---|---|---|---|---|---|\n$HEADER\n张三,1,3,100,80,1,2")

        assertEquals(1, result.rows.size)
    }

    @Test
    fun `数据行后的无逗号解释行被跳过`() {
        val result = draft("$HEADER\n张三,1,3,100,80,1,2\n以上共 1 人")

        assertEquals(1, result.rows.size)
    }

    // ------------------------------------------------------------------
    // 中文输入法脏输入：引号外全角逗号归一化（PRD FR-1.2 清障）
    // ------------------------------------------------------------------

    @Test
    fun `整行全角逗号 引号外归一化为半角后正常解析`() {
        // vivo 等中文输入法会把半角逗号自动转全角「，」，整行没有 ASCII 逗号。
        val result = draft("Alice，1，3，100，95，12，11")

        val row = result.rows.single()
        assertEquals("Alice", row.rawName)
        assertEquals(3, row.totalStars)
        assertEquals(2, row.attacks.size)
        assertEquals(100, row.attacks[0].destruction)
        assertEquals(95, row.attacks[1].destruction)
        assertEquals(12, row.attacks[0].opponentRank)
        assertEquals(11, row.attacks[1].opponentRank)
    }

    @Test
    fun `引号内的全角逗号保留 不拆成两列`() {
        val result = draft("\"A，B\",1，3，100，95，12，11")

        assertEquals("A，B", result.rows.single().rawName)
        assertEquals(3, result.rows.single().totalStars)
    }

    @Test
    fun `全角逗号表头也能识别并跳过`() {
        val result = draft(
            "成员名，排名，总星数，进攻1摧毁率，进攻2摧毁率，进攻1对手序号，进攻2对手序号\n" +
                "Alice，1，3，100，95，12，11",
        )

        assertEquals(1, result.rows.size)
        assertEquals("Alice", result.rows.single().rawName)
    }

    @Test
    fun `半角逗号行为不受全角归一化影响`() {
        val result = draft("$HEADER\nAlice,1,3,100,95,12,11")

        assertEquals("Alice", result.rows.single().rawName)
        assertEquals(2, result.rows.single().attacks.size)
    }

    // ------------------------------------------------------------------
    // 列序守卫（PRD FR-1.2 / 7.5）
    // ------------------------------------------------------------------

    @Test
    fun `列序守卫 第4列出现对手序号 直接拒绝且说明正确列序`() {
        val result = parse(
            "成员名,排名,总星数,进攻1对手序号,进攻1摧毁率,进攻2对手序号,进攻2摧毁率\n" +
                "张三,1,3,1,100,2,80",
        )

        assertRejected(result, "正确列序")
        assertRejected(result, "对手序号")
        assertEquals(
            "列序守卫问题必须定位到表头行",
            1,
            result.issues.first { it.severity == com.cocwar.next.domain.imports.ImportIssueSeverity.ERROR }
                .rowNumber,
        )
    }

    // ------------------------------------------------------------------
    // 两种事件类型的槽位（PRD FR-1.3）
    // ------------------------------------------------------------------

    @Test
    fun `联赛只有1个进攻槽位`() {
        val result = draft("$HEADER\n张三,1,3,100\n李四,2,2,80", WarType.LEAGUE)

        assertEquals(WarType.LEAGUE, result.type)
        assertEquals(1, result.rows[0].attacks.size)
        assertEquals(1, result.rows[0].attacks.single().order)
        assertEquals(100, result.rows[0].attacks.single().destruction)
    }

    @Test
    fun `联赛 第5列非空 拒绝解析`() {
        assertRejected(parse("$HEADER\n张三,1,3,100,80,1,2", WarType.LEAGUE), "联赛只能有 1 次进攻")
    }

    @Test
    fun `联赛 第7列对手序号非空 拒绝解析`() {
        assertRejected(parse("$HEADER\n张三,1,3,100,,1,2", WarType.LEAGUE), "联赛只能有 1 次进攻")
    }

    // ------------------------------------------------------------------
    // 联赛第二槽位的「没有第二刀」三种写法（PRD FR-1.3 / FR-7.5 对接）
    //
    // 回归锁：OCR 通道对缺失的第 2 刀写 `-1`，外部 AI 按「未进攻填 0」写 `0`，
    // 旧实现把两者都当成「填了第二刀」直接拒绝，联赛战报因此 100% 解析失败。
    // ------------------------------------------------------------------

    @Test
    fun `联赛 第5与第7列写-1 视为没有第二刀 解析成功`() {
        val result = draft("$HEADER\n张三,1,2,100,-1,-1,-1", WarType.LEAGUE)

        assertEquals(1, result.rows.single().attacks.size)
        assertEquals(100, result.rows.single().attacks.single().destruction)
    }

    @Test
    fun `联赛 第5与第7列写0 视为没有第二刀 解析成功`() {
        val result = draft("$HEADER\n张三,1,2,100,0,1,0", WarType.LEAGUE)

        assertEquals(1, result.rows.single().attacks.size)
        assertEquals(100, result.rows.single().attacks.single().destruction)
        assertEquals(1, result.rows.single().attacks.single().opponentRank)
    }

    @Test
    fun `联赛 第二槽位的-1不产生多余提示`() {
        val result = parse("$HEADER\n张三,1,2,100,-1,-1,-1", WarType.LEAGUE)

        assertFalse("解析不应失败：${result.issues}", result.hasErrors)
        assertTrue("联赛没有第二个槽位，不该出现提示：${result.issues}", result.issues.isEmpty())
    }

    @Test
    fun `联赛 第7列填了对手序号仍然拒绝`() {
        assertRejected(parse("$HEADER\n张三,1,3,100,-1,1,12", WarType.LEAGUE), "联赛只能有 1 次进攻")
    }

    @Test
    fun `名字含未转义全角逗号时按数字后缀合并首列`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "小样，我就这样,17,6,100,100,11,12\n"
        val result = CsvImportParser.parse(csv, WarType.WAR, 1_700_000_000_000L)

        assertTrue("应解析成功：${result.issues}", result.draft != null)
        assertEquals("小样，我就这样", result.draft!!.rows.single().rawName)
        // 既有契约：rank 一律按行序 1..N，排名列不一致只记 warning（PRD FR-1.6）。
        assertEquals(1, result.draft!!.rows.single().rank)
    }

    @Test
    fun `正常名字行不被逗号合并逻辑误伤`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "普通成员,1,6,100,100,3,4\n"
        val result = CsvImportParser.parse(csv, WarType.WAR, 1_700_000_000_000L)

        assertTrue("应解析成功：${result.issues}", result.draft != null)
        assertEquals("普通成员", result.draft!!.rows.single().rawName)
        assertEquals(6, result.draft!!.rows.single().totalStars)
    }
}