package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RosterTextTest {

    @Test
    fun `question-mark name is kept and new-member status is ignored`() {
        val cell = RosterText.parseCellText("？？\n新成员")
        assertEquals("？？", cell.name)
        assertEquals("", cell.role)
    }

    @Test
    fun `单格解析名字与职位`() {
        val cell = RosterText.parseCellText("1. 落霞\n长老")
        assertEquals(1, cell.rank)
        assertEquals("落霞", cell.name)
        assertEquals("长老", cell.role)
    }

    @Test
    fun `整段 HTML 表格解析`() {
        val html = "<table>" +
            "<tr><td>1</td><td><img src=x></td><td>落霞</td><td>长老</td></tr>" +
            "<tr><td>2</td><td></td><td>淡定</td><td>成员</td></tr>" +
            "</table>"
        val rows = RosterText.parseFullPanel(html)
        assertEquals(2, rows.size)
        assertEquals(1, rows[0].rank)
        assertEquals("落霞", rows[0].name)
        assertEquals("长老", rows[0].role)
        assertEquals("淡定", rows[1].name)
    }

    @Test
    fun `标签格式读出名字职位与两个捐赠数`() {
        val cell = RosterText.parseCellText(
            "名次：5\n名字：GuoAn\n职位：\n近期增援：0\n近期收到：163",
        )
        assertEquals(5, cell.rank)
        assertEquals("GuoAn", cell.name)
        assertEquals("", cell.role)
        assertEquals(0, cell.donated)
        assertEquals(163, cell.received)
    }

    @Test
    fun `捐赠数容忍千位分隔与读不清`() {
        val cell = RosterText.parseCellText("名次：3\n名字：海阔天空\n职位：副首领\n近期增援：4 340\n近期收到：")
        assertEquals(4340, cell.donated)
        assertEquals(null, cell.received, "读不清必须是 null，不能当成 0")
    }

    @Test
    fun `职位中英文归一化`() {
        assertEquals("首领", RosterText.normalizeRole("leader"))
        assertEquals("副首领", RosterText.normalizeRole("coLeader"))
        assertEquals("长老", RosterText.normalizeRole("长者"))
        assertEquals("成员", RosterText.normalizeRole("member"))
        assertNull(RosterText.normalizeRole("长老级"))
    }

    @Test
    fun `网格按格子顺序回填`() {
        val slots = listOf(
            RosterCellSlot("f1", 0, 0, 0, 0),
            RosterCellSlot("f1", 1, 1, 0, 1),
        )
        val rows = RosterText.parseSheet("1. 落霞\n长老\n2. 淡定\n成员", slots)
        assertEquals(2, rows.size)
        assertEquals("落霞", rows[0].name)
        assertEquals(2, rows[1].rank)
        assertEquals("f1#1", rows[1].source)
    }

    @Test
    fun `增援数字行被忽略`() {
        assertNull(RosterText.parseLine("近期增援"))
        assertNull(RosterText.parseLine("9531"))
    }
}
