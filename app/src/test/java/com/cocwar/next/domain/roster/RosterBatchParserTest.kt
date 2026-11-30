package com.cocwar.next.domain.roster

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批量更新文本解析（PRD FR-6.9 七类脏输入）：不抛异常，逐条给出 warnings / errors。
 */
class RosterBatchParserTest {

    private fun warningsOf(rawText: String): List<String> = RosterBatchParser.parse(rawText).warnings

    private fun errorsOf(rawText: String): List<String> = RosterBatchParser.parse(rawText).errors

    @Test
    fun `整行无逗号时视为只有名字且职位为成员`() {
        val result = RosterBatchParser.parse("张三")

        assertEquals(listOf(RosterBatchEntry("张三", Role.MEMBER, sourceIndex = 0)), result.entries)
        assertTrue(result.warnings.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `中英文职位都能识别`() {
        val result = RosterBatchParser.parse(
            """
            甲,首领
            乙,副首领
            丙,长老
            丁,成员
            戊,leader
            己,coLeader
            庚,viceLeader
            辛,elder
            壬,member
            """.trimIndent(),
        )

        assertEquals(
            listOf(
                Role.LEADER,
                Role.CO_LEADER,
                Role.ELDER,
                Role.MEMBER,
                Role.LEADER,
                Role.CO_LEADER,
                Role.CO_LEADER,
                Role.ELDER,
                Role.MEMBER,
            ),
            result.entries.map { it.role },
        )
    }

    @Test
    fun `长者和长老等价归一为长老`() {
        val result = RosterBatchParser.parse("甲,长者\n乙,长老")

        assertEquals(listOf(Role.ELDER, Role.ELDER), result.entries.map { it.role })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `无法识别的职位记warning并落成员`() {
        val result = RosterBatchParser.parse("张三,长老级")

        assertEquals(listOf(RosterBatchEntry("张三", Role.MEMBER, sourceIndex = 0)), result.entries)
        assertEquals(1, result.warnings.size)
        assertTrue(result.warnings.single().contains("职位「长老级」无法识别，已按成员处理"))
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `行首为空时记error并丢弃该行`() {
        val result = RosterBatchParser.parse(",首领\n , 长老\n张三, elder")

        assertEquals(listOf("张三"), result.entries.map { it.name })
        assertEquals(Role.ELDER, result.entries.single().role)
        assertEquals(2, result.errors.size)
        assertTrue(result.errors.all { it.contains("已忽略无法解析的行") })
    }

    @Test
    fun `空行与纯空白行被忽略`() {
        val result = RosterBatchParser.parse("\n  \n\t\n张三,首领\n\n")

        assertEquals(1, result.entries.size)
        assertTrue(result.warnings.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `同名两行都保留 并按occurrence排序`() {
        val result = RosterBatchParser.parse("张三,长老\n张三,首领")

        assertEquals(
            listOf(
                RosterBatchEntry("张三", Role.ELDER, occurrence = 0, sourceIndex = 0),
                RosterBatchEntry("张三", Role.LEADER, occurrence = 1, sourceIndex = 1),
            ),
            result.entries,
        )
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `表头行自动跳过`() {
        val result = RosterBatchParser.parse(
            "名字,职位\n张三,首领\n昵称\n姓名\n成员名\n李四, elder",
        )

        assertEquals(listOf("张三", "李四"), result.entries.map { it.name })
        assertEquals(Role.ELDER, result.entries[1].role)
        assertTrue(result.warnings.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `表头变体 名字加身份 也被跳过`() {
        val result = RosterBatchParser.parse("名字,身份\n张三,首领")

        assertEquals(listOf("张三"), result.entries.map { it.name })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `BOM与Markdown围栏被剥离`() {
        val raw = "```\n\uFEFF张三,首领\n\uFEFF李四\n```"

        val result = RosterBatchParser.parse(raw)

        assertEquals(listOf("张三", "李四"), result.entries.map { it.name })
        assertTrue(result.warnings.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `全角逗号也可作为列分隔符`() {
        val result = RosterBatchParser.parse("张三，首领\n李四，长老")

        assertEquals(listOf("张三", "李四"), result.entries.map { it.name })
        assertEquals(listOf(Role.LEADER, Role.ELDER), result.entries.map { it.role })
    }

    @Test
    fun `未加引号的名字含半角或全角逗号也能解析`() {
        val result = RosterBatchParser.parse(
            "小样,我就这样,长老\nA,B,首领\nC，D，成员",
        )

        assertEquals(listOf("小样,我就这样", "A,B", "C，D"), result.entries.map { it.name })
        assertEquals(listOf(Role.ELDER, Role.LEADER, Role.MEMBER), result.entries.map { it.role })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `超过两列时记warning并取前两列`() {
        val result = RosterBatchParser.parse("张三,首领,备注")

        assertEquals(listOf(RosterBatchEntry("张三", Role.LEADER, sourceIndex = 0)), result.entries)
        assertEquals(1, result.warnings.size)
        assertTrue(result.warnings.single().contains("超过两列"))
    }

    @Test
    fun `空文本返回空结果且不报错`() {
        val result = RosterBatchParser.parse("")

        assertTrue(result.entries.isEmpty())
        assertTrue(result.warnings.isEmpty())
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `每行名字与职位都trim`() {
        val result = RosterBatchParser.parse("   张三 ,  首领  ")

        assertEquals(RosterBatchEntry("张三", Role.LEADER, sourceIndex = 0), result.entries.single())
    }

    @Test
    fun `兼容CRLF与CR换行`() {
        val result = RosterBatchParser.parse("张三,首领\r\n李四,长老\r王五")

        assertEquals(listOf("张三", "李四", "王五"), result.entries.map { it.name })
    }

    @Test
    fun `错误与warning可同时出现且顺序稳定`() {
        val result = RosterBatchParser.parse(",首领\n张三,长老级\n李四,首领")

        assertEquals(listOf("张三", "李四"), result.entries.map { it.name })
        assertEquals(1, result.errors.size)
        assertEquals(1, result.warnings.size)
        assertTrue(result.errors.single().startsWith("第 1 行"))
        assertTrue(result.warnings.single().startsWith("第 2 行"))
    }

    @Test
    fun `职位大小写与分隔符变体归一`() {
        val result = RosterBatchParser.parse("甲,Co_Leader\n乙,VICE-LEADER\n丙,Elder")

        assertEquals(
            listOf(Role.CO_LEADER, Role.CO_LEADER, Role.ELDER),
            result.entries.map { it.role },
        )
    }

    @Test
    fun `空职位按成员处理且不记warning`() {
        val result = RosterBatchParser.parse("张三,\n李四,")

        assertEquals(listOf(Role.MEMBER, Role.MEMBER), result.entries.map { it.role })
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun `引号内中文逗号保留在名字中且职位正常`() {
        val result = RosterBatchParser.parse("\"小样，我就这样\",长老\n\"A,B\",首领\n普通成员,成员")

        assertEquals(listOf("小样，我就这样", "A,B", "普通成员"), result.entries.map { it.name })
        assertEquals(listOf(Role.ELDER, Role.LEADER, Role.MEMBER), result.entries.map { it.role })
        assertTrue(result.errors.isEmpty())
    }
}