package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三张备份 CSV 的编解码（PRD 7.2 / 7.6）。
 *
 * 断言全部来自 PRD 明文：冻结列序、UTF-8 BOM、`\n` 行尾、RFC 4180 转义、
 * 空值空串、缺列兜底。
 */
class BackupCsvCodecTest {

    // ------------------------------------------------------------------
    // 编码格式（PRD 7.2 通用规则）
    // ------------------------------------------------------------------

    @Test
    fun `events 编码 带BOM 表头与行尾LF`() {
        val text = BackupCsvCodec.encodeEvents(listOf(BackupTestData.warEvent()))

        assertTrue("必须带 UTF-8 BOM", text.startsWith("\uFEFF"))
        val lines = text.removePrefix("\uFEFF").split("\n")
        assertEquals(BackupTestData.EVENTS_HEADER, lines[0])
        assertEquals("evt-war-1,0261101,war,0,6,87.5%,0,${BackupTestData.NOW}", lines[1])
        assertEquals("行尾统一 \\n（split 后最后一个为空串）", "", lines.last())
    }

    @Test
    fun `members 编码列序与空值空串`() {
        val text = BackupCsvCodec.encodeMembers(listOf(BackupTestData.warMember()))

        val lines = text.removePrefix("\uFEFF").split("\n")
        assertEquals(BackupTestData.MEMBERS_HEADER, lines[0])
        assertEquals(
            "evt-war-1,1,余味,member,3,100,0,1,,member-key-1,余味,3,,confirmed",
            lines[1],
        )
    }

    @Test
    fun `roster 编码 空值写空串`() {
        val text = BackupCsvCodec.encodeRoster(
            listOf(BackupTestData.rosterRow(joinedAt = null, memberKey = null, sortOrder = null)),
        )

        val lines = text.removePrefix("\uFEFF").split("\n")
        assertEquals(BackupTestData.ROSTER_HEADER, lines[0])
        assertEquals("余味,member,1,,,", lines[1])
    }

    // ------------------------------------------------------------------
    // roundtrip
    // ------------------------------------------------------------------

    @Test
    fun `events roundtrip 逐字段相等`() {
        val rows = listOf(BackupTestData.warEvent(), BackupTestData.leagueEvent())

        val decoded = BackupCsvCodec.decodeEvents(BackupCsvCodec.encodeEvents(rows))

        assertNull(decoded.error)
        assertEquals(rows, decoded.rows)
    }

    @Test
    fun `members roundtrip 含原始星数与pending`() {
        val row = BackupTestData.warMember(
            attack1 = BackupAttackRow(destruction = 100, opponentRank = 2, rawStars = 3),
            attack2 = BackupAttackRow(destruction = 95, opponentRank = null, rawStars = 2),
            linkStatus = LinkStatus.PENDING,
            rawName = "余 味",
        )

        val decoded = BackupCsvCodec.decodeMembers(BackupCsvCodec.encodeMembers(listOf(row)))

        assertNull(decoded.error)
        assertEquals(listOf(row), decoded.rows)
        assertEquals(LinkStatus.PENDING, decoded.rows.single().linkStatus)
        assertEquals(3, decoded.rows.single().attack1?.rawStars)
        assertNull(decoded.rows.single().attack2?.opponentRank)
    }

    @Test
    fun `roster roundtrip 含joinedAt null与排序恢复`() {
        val rows = listOf(
            BackupTestData.rosterRow(nickname = "余味", sortOrder = 1024),
            BackupTestData.rosterRow(nickname = "张三", role = Role.LEADER, inRoster = false, joinedAt = null, memberKey = null, sortOrder = 2048),
        )

        val decoded = BackupCsvCodec.decodeRoster(BackupCsvCodec.encodeRoster(rows))

        assertNull(decoded.error)
        assertEquals(rows, decoded.rows)
        assertEquals(listOf(1024, 2048), decoded.rows.map { it.sortOrder })
        assertNull(decoded.rows[1].joinedAt)
    }

    @Test
    fun `名字含逗号引号换行 RFC4180 往返一致`() {
        val trickyName = "余味, \"小号\"\n第二行"
        val member = BackupTestData.warMember(playerName = trickyName, rawName = trickyName)

        val decoded = BackupCsvCodec.decodeMembers(BackupCsvCodec.encodeMembers(listOf(member)))

        assertNull(decoded.error)
        assertEquals(trickyName, decoded.rows.single().playerName)
        assertEquals(trickyName, decoded.rows.single().rawName)
    }

    // ------------------------------------------------------------------
    // 解码兼容：BOM / CRLF / 无表头 / 额外列
    // ------------------------------------------------------------------

    @Test
    fun `BOM与CRLF 解码正常`() {
        val text = "\uFEFF" + BackupTestData.EVENTS_HEADER + "\r\n" +
            "evt-war-1,0261101,war,0,6,87.5%,0,${BackupTestData.NOW}\r\n"

        val decoded = BackupCsvCodec.decodeEvents(text)

        assertNull(decoded.error)
        assertEquals(1, decoded.rows.size)
        assertEquals("evt-war-1", decoded.rows.single().eventKey)
    }

    @Test
    fun `没有表头也能解码`() {
        val text = "evt-war-1,0261101,war,0,6,87.5%,0,${BackupTestData.NOW}\n"

        val decoded = BackupCsvCodec.decodeEvents(text)

        assertNull(decoded.error)
        assertEquals(1, decoded.rows.size)
    }

    @Test
    fun `额外列被忽略 列序只许追加`() {
        val text = BackupTestData.ROSTER_HEADER + ",未来列A,未来列B\n" +
            "余味,member,1,${BackupTestData.NOW},member-key-1,1024,x,y\n"

        val decoded = BackupCsvCodec.decodeRoster(text)

        assertNull(decoded.error)
        assertEquals(1024, decoded.rows.single().sortOrder)
    }

    @Test
    fun `空文本解码为空行零错误 由Reader判定EMPTY`() {
        val decoded = BackupCsvCodec.decodeEvents("")

        assertNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    // ------------------------------------------------------------------
    // 缺列兜底（PRD 7.2 / 7.6）
    // ------------------------------------------------------------------

    @Test
    fun `旧members缺对手序号列 按本人排名兜底`() {
        // 7 列：事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率
        val text = "evt-war-1,3,余味,member,3,100,0\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNull(decoded.error)
        val row = decoded.rows.single()
        assertEquals("对位 = 本人排名（PRD 7.6）", 3, row.attack1?.opponentRank)
        assertEquals(3, row.attack2?.opponentRank)
        assertTrue(decoded.warnings.any { "对手序号" in it })
    }

    @Test
    fun `旧members缺原始名字与关联状态与原始星数 按7_2兜底`() {
        // 10 列：到「成员ID」；原始名字/原始星数/关联状态缺失
        val text = "evt-war-1,1,余味1,member,2,90,0,1,2,member-key-1\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNull(decoded.error)
        val row = decoded.rows.single()
        assertEquals("原始名字缺列取成员名", "余味1", row.rawName)
        assertNull(row.attack1?.rawStars)
        assertNull(row.attack2?.rawStars)
        assertEquals(LinkStatus.CONFIRMED, row.linkStatus)
        assertEquals("member-key-1", row.memberKey)
    }

    @Test
    fun `旧roster只有三列 排序按文件行序生成 加入时间为未知`() {
        val text = "余味,member,1\n张三,elder,0\n"

        val decoded = BackupCsvCodec.decodeRoster(text)

        assertNull(decoded.error)
        assertEquals(listOf(1, 2), decoded.rows.map { it.sortOrder })
        assertNull(decoded.rows[0].joinedAt)
        assertNull(decoded.rows[0].memberKey)
        assertTrue(decoded.warnings.any { "排序" in it })
        assertTrue(decoded.warnings.any { "加入时间" in it })
    }

    // ------------------------------------------------------------------
    // 坏行：整体失败、不返回半份数据
    // ------------------------------------------------------------------

    @Test
    fun `非法枚举 整表失败且不返回任何行`() {
        val text = "evt-war-1,1,余味,superman,3,100,0\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `摧毁率越界 整表失败`() {
        val text = "evt-war-1,1,余味,member,3,101,0\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `列数不足 整表失败`() {
        val decoded = BackupCsvCodec.decodeMembers("evt-war-1,1,余味\n")

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `引号未闭合 整表失败`() {
        val decoded = BackupCsvCodec.decodeRoster("\"余味,member,1\n")

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `布尔列非法 整表失败`() {
        val decoded = BackupCsvCodec.decodeRoster("余味,member,2\n")

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `有对手序号却缺摧毁率 整表失败`() {
        val text = "evt-war-1,1,余味,member,3,,,2\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `事件类型与轮次不符 整表失败`() {
        val text = "evt-war-1,0261101,war,1,6,87.5%,0,${BackupTestData.NOW}\n"

        val decoded = BackupCsvCodec.decodeEvents(text)

        assertNotNull(decoded.error)
        assertTrue(decoded.rows.isEmpty())
    }

    @Test
    fun `联赛事件轮次必须1到7`() {
        val text = "evt-league-1,1260701,league,8,3,100.0%,1,${BackupTestData.NOW2}\n"

        val decoded = BackupCsvCodec.decodeEvents(text)

        assertNotNull(decoded.error)
    }

    @Test
    fun `league行第二槽位留空解码为null`() {
        val text = "evt-league-1,1,张三,elder,2,80,,1,,member-key-2,张三,,,\n"

        val decoded = BackupCsvCodec.decodeMembers(text)

        assertNull(decoded.error)
        assertNull(decoded.rows.single().attack2)
        assertEquals(80, decoded.rows.single().attack1?.destruction)
    }
}
