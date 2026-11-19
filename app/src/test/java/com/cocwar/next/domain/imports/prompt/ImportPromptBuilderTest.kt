package com.cocwar.next.domain.imports.prompt

import com.cocwar.next.domain.imports.ImportPromptContext
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外部 AI 提示词（PRD FR-1.9 / FR-9.1 / FR-9.2 / FR-9.3）。
 *
 * 断言只针对 PRD 明文要求：7 列表头、四条正确性底线、auto 类型判定、
 * 联赛与部落战差异、60 名注入上限、每行 6 名、花名册两列、易混名对 ≤12。
 */
class ImportPromptBuilderTest {

    private companion object {
        const val WAR_HEADER = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"
    }

    private fun roster(count: Int): List<String> = (1..count).map { "成员" + it.toString().padStart(2, '0') }

    // ------------------------------------------------------------------
    // 战报提示词
    // ------------------------------------------------------------------

    @Test
    fun `战报提示词包含7列表头且逐字输出`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, listOf("张三"))

        assertTrue(prompt.contains(WAR_HEADER))
    }

    @Test
    fun `战报提示词包含四条正确性底线`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, listOf("张三"))

        assertTrue("只转录我方", prompt.contains("只转录我方成员"))
        assertTrue("空列留位", prompt.contains("空列留位"))
        assertTrue("看不清填 -1", prompt.contains("看不清填 -1"))
        assertTrue("星数与摧毁率不互推", prompt.contains("星数与摧毁率不互推"))
        assertTrue("总星数直接抄游戏显示值", prompt.contains("总星数直接抄游戏显示值"))
    }

    @Test
    fun `战报提示词写清楚auto类型判定规则`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, listOf("张三"))

        assertTrue(prompt.contains("TYPE=UNKNOWN"))
        assertTrue(prompt.contains("TYPE=LEAGUE"))
        assertTrue(prompt.contains("TYPE=WAR"))
        assertTrue("类型不明时不得猜", prompt.contains("不要强行套用"))
    }

    @Test
    fun `联赛与部落战的槽位规则不同`() {
        val warPrompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, listOf("张三"))
        val leaguePrompt = ImportPromptBuilder.warReportPrompt(WarType.LEAGUE, listOf("张三"))

        assertTrue(warPrompt.contains("每人 2 次进攻"))
        assertTrue(leaguePrompt.contains("每人只有 1 次进攻"))
        assertTrue("联赛第二槽位必须留空", leaguePrompt.contains("必须留空"))
        assertFalse(leaguePrompt.contains("每人 2 次进攻"))
    }

    @Test
    fun `名单注入最多60个`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, roster(61))

        assertTrue("第 60 个应注入", prompt.contains("成员60"))
        assertFalse("第 61 个不应注入", prompt.contains("成员61"))
        assertEquals("名单每行 6 个 ⇒ 60 个名字共 10 行", 10, nameLines(prompt).size)
    }

    @Test
    fun `名单每行6个`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, roster(7))

        val lines = nameLines(prompt)
        assertEquals(2, lines.size)
        assertEquals(5, lines[0].count { it == ',' })
        assertEquals("成员01", lines[0].substringBefore(','))
        assertEquals(0, lines[1].count { it == ',' })
        assertEquals("成员07", lines[1])
    }

    // ------------------------------------------------------------------
    // 花名册提示词
    // ------------------------------------------------------------------

    @Test
    fun `花名册提示词输出两列表头与职位取值`() {
        val prompt = ImportPromptBuilder.rosterPrompt(listOf("张三", "李四"))

        assertTrue(prompt.contains("名字,职位"))
        assertTrue(prompt.contains("leader（首领）"))
        assertTrue(prompt.contains("coLeader（副首领）"))
        assertTrue(prompt.contains("elder（长老，"))
        assertTrue(prompt.contains("member（成员）"))
    }

    @Test
    fun `花名册提示词包含易混名对`() {
        val prompt = ImportPromptBuilder.rosterPrompt(listOf("余味", "余味1", "张三"))

        assertTrue(prompt.contains("易混名提醒"))
        assertTrue(prompt.contains("「余味」 与 「余味1」"))
        assertTrue("相似度按 FR-1.5 计算并展示", prompt.contains("相似度 0.67"))
    }

    @Test
    fun `易混名对最多12对`() {
        val names = listOf("测试名字甲", "测试名字乙", "测试名字丙", "测试名字丁", "测试名字戊", "测试名字己", "测试名字庚", "测试名字辛")
        val prompt = ImportPromptBuilder.rosterPrompt(names)

        val pairLines = prompt.lines().filter { line ->
            Regex("^\\d+\\. 「.+」 与 「.+」（相似度 .+）$").matches(line)
        }
        assertEquals(12, pairLines.size)
    }

    @Test
    fun `花名册提示词同样受60个名字上限约束`() {
        val prompt = ImportPromptBuilder.rosterPrompt(roster(61))

        assertTrue(prompt.contains("成员60"))
        assertFalse(prompt.contains("成员61"))
    }

    @Test
    fun `空名单不崩溃且给出空标记`() {
        val prompt = ImportPromptBuilder.rosterPrompt(emptyList())

        assertTrue(prompt.contains("共 0 个"))
        assertTrue(prompt.contains("（空）"))
        assertTrue("无易混名时明确写无", prompt.contains("（无）"))
    }

    // ------------------------------------------------------------------
    // 上下文隔离（PRD FR-9）：两种提示词都要首尾各压一次
    // ------------------------------------------------------------------

    @Test
    fun `两种提示词都以隔离声明开头并以复核结尾`() {
        val war = ImportPromptBuilder.warReportPrompt(WarType.WAR, listOf("张三"))
        val roster = ImportPromptBuilder.rosterPrompt(listOf("张三"))

        listOf(war to "战报", roster to "花名册").forEach { (prompt, label) ->
            val firstLine = prompt.lineSequence().first { it.isNotBlank() }
            assertTrue("$label 提示词第一条必须是隔离声明，实际是：$firstLine", firstLine == ImportPromptBuilder.ISOLATION_HEADER)
            val lastLine = prompt.lineSequence().last { it.isNotBlank() }
            assertTrue("$label 提示词最后一条必须是隔离复核，实际是：$lastLine", lastLine == ImportPromptBuilder.ISOLATION_TAIL)
            assertTrue("$label 隔离声明要写明忽略历史消息", prompt.contains("历史"))
        }
    }

    @Test
    fun `隔离声明不影响名单与易混名段的结构`() {
        val prompt = ImportPromptBuilder.warReportPrompt(WarType.WAR, roster(7))

        assertEquals("名单仍然每行 6 个", 2, nameLines(prompt).size)
        assertTrue("名单段仍完整", prompt.contains("【在册名单（共 7 个"))
    }

    // ------------------------------------------------------------------
    // ImportPromptContext 重载（UI 直接调用）
    // ------------------------------------------------------------------

    @Test
    fun `context重载与基础重载输出一致`() {
        val names = listOf("余味", "余味1")
        val context = ImportPromptContext(type = WarType.LEAGUE, rosterNames = names)

        assertEquals(
            ImportPromptBuilder.warReportPrompt(WarType.LEAGUE, names),
            ImportPromptBuilder.warReportPrompt(context),
        )
        assertEquals(
            ImportPromptBuilder.rosterPrompt(names),
            ImportPromptBuilder.rosterPrompt(context),
        )
    }

    /** 提取「在册名单」标题之后、下一个空行之前的名字行。 */
    private fun nameLines(prompt: String): List<String> {
        val lines = prompt.lines()
        val start = lines.indexOfFirst { it.startsWith("【在册名单") }
        assertTrue("提示词必须包含在册名单段", start >= 0)
        return lines.drop(start + 1).takeWhile { it.isNotBlank() }
    }
}
