package com.cocwar.next.domain.rule.naming

import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 战报名 SAABBCC 生成 / 解析 / 取号（PRD 4.3 / 4.3.1）。
 */
class WarNamingTest {

    // ---------- 生成 ----------

    @Test
    fun `生成部落战名是七位SAABBCC`() {
        val name = WarNaming.format(year = 2026, month = 11, sequence = 1, type = WarType.WAR)

        assertEquals("0261101", name)
        assertEquals(7, name.length)
        assertEquals('0', name[0])
        assertEquals("26", name.substring(1, 3))
        assertEquals("11", name.substring(3, 5))
        assertEquals("01", name.substring(5, 7))
    }

    @Test
    fun `生成联赛名首位为1`() {
        assertEquals("1260307", WarNaming.format(year = 2026, month = 3, sequence = 7, type = WarType.LEAGUE))
        assertEquals("0260199", WarNaming.format(year = 2026, month = 1, sequence = 99, type = WarType.WAR))
    }

    @Test
    fun `生成时序号或日期越界抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 11, 100, WarType.WAR)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 11, 0, WarType.WAR)
        }
        // 联赛只有 1..7 场：第 8 场必须被拒绝（PRD 4.3.1）。
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 11, 8, WarType.LEAGUE)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 0, 1, WarType.WAR)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 13, 1, WarType.WAR)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(1999, 11, 1, WarType.WAR)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2100, 11, 1, WarType.WAR)
        }
    }

    // ---------- 解析 ----------

    @Test
    fun `生成与解析往返一致`() {
        val war = StandardWarName(WarType.WAR, year = 2026, month = 11, sequence = 1)
        val league = StandardWarName(WarType.LEAGUE, year = 2026, month = 3, sequence = 7)
        val warLast = StandardWarName(WarType.WAR, year = 2099, month = 12, sequence = 99)

        assertEquals(war, WarNaming.parse(WarNaming.format(2026, 11, 1, WarType.WAR)))
        assertEquals(league, WarNaming.parse(WarNaming.format(2026, 3, 7, WarType.LEAGUE)))
        assertEquals(warLast, WarNaming.parse(WarNaming.format(2099, 12, 99, WarType.WAR)))
    }

    @Test
    fun `解析已知战报名`() {
        assertEquals(
            StandardWarName(WarType.WAR, 2026, 11, 1),
            WarNaming.parse("0261101"),
        )
        assertEquals(
            StandardWarName(WarType.LEAGUE, 2026, 11, 7),
            WarNaming.parse("1261107"),
        )
        assertEquals(
            StandardWarName(WarType.WAR, 2099, 1, 1),
            WarNaming.parse("0990101"),
        )
    }

    @Test
    fun `非标准名解析返回null`() {
        val nonStandardNames = listOf(
            "",                       // 空串
            "自定义战报",              // 自定义名
            "026110",                 // 长度不足
            "02611011",               // 长度超出
            "02611A1",                // 含非数字
            "2261101",                // S 不是 0/1
            "0261100",                // 部落战 CC = 00
            "0261301",                // 月份 13
            "0260001",                // 月份 00
            "1261108",                // 联赛 CC = 08（PRD 4.3：其余视为非标准名）
            "1261100",                // 联赛 CC = 00
        )

        nonStandardNames.forEach { name ->
            assertNull("「$name」应视为非标准名", WarNaming.parse(name))
        }
    }

    @Test
    fun `StandardWarName自身也校验年份月份序号`() {
        assertThrows(IllegalArgumentException::class.java) {
            StandardWarName(WarType.WAR, year = 1999, month = 1, sequence = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            StandardWarName(WarType.WAR, year = 2026, month = 13, sequence = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            StandardWarName(WarType.LEAGUE, year = 2026, month = 1, sequence = 8)
        }
    }

    // ---------- 部落战取号：当月最大 CC + 1 ----------

    @Test
    fun `部落战取号 当月无标准名时为1`() {
        assertEquals(1, WarNaming.nextWarSequence(emptyList(), 2026, 11))
        assertEquals(1, WarNaming.nextWarSequence(listOf("自定义战报"), 2026, 11))
    }

    @Test
    fun `部落战取号 取当月最大值加一`() {
        assertEquals(3, WarNaming.nextWarSequence(listOf("0261101", "0261102"), 2026, 11))
        // 最大值而不是场次数：已有 02、05 ⇒ 下一场是 06。
        assertEquals(6, WarNaming.nextWarSequence(listOf("0261105", "0261102"), 2026, 11))
    }

    @Test
    fun `部落战取号 忽略其他月份其他年份与联赛名`() {
        val names = listOf(
            "0261009", // 同年不同月
            "0251109", // 同月不同年
            "1261105", // 联赛名不影响部落战序号
            "旧编码",
        )

        assertEquals(1, WarNaming.nextWarSequence(names, 2026, 11))
    }

    @Test
    fun `部落战取号 最大值为99时返回100表示序号用尽`() {
        // CC 只有两位（01..99）；返回 100 时调用方必须拒绝新建，format 也会拒绝它。
        assertEquals(100, WarNaming.nextWarSequence(listOf("0261199"), 2026, 11))
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 11, 100, WarType.WAR)
        }
    }

    // ---------- 联赛取号：当月未使用的最小 1..7 ----------

    @Test
    fun `联赛取号 当月无场次时为1`() {
        assertEquals(1, WarNaming.nextLeagueRound(emptyList(), 2026, 11))
        assertEquals(1, WarNaming.nextLeagueRound(listOf("0261101"), 2026, 11))
    }

    @Test
    fun `联赛取号 取最小未使用序号`() {
        assertEquals(3, WarNaming.nextLeagueRound(listOf("1261101", "1261102"), 2026, 11))
        assertEquals(2, WarNaming.nextLeagueRound(listOf("1261101", "1261103"), 2026, 11))
        assertEquals(7, WarNaming.nextLeagueRound(listOf("1261101", "1261102", "1261103", "1261104", "1261105", "1261106"), 2026, 11))
    }

    @Test
    fun `联赛取号 忽略其他月份与部落战名`() {
        val names = listOf("1261001", "1261002", "0261101", "自定义")

        assertEquals(1, WarNaming.nextLeagueRound(names, 2026, 11))
    }

    @Test
    fun `联赛满7场返回null 第8场被拒绝`() {
        val fullMonth = (1..7).map { WarNaming.format(2026, 11, it, WarType.LEAGUE) }

        assertNull(WarNaming.nextLeagueRound(fullMonth, 2026, 11))
        // 满场后即使再尝试生成第 8 场也会被 format 拒绝（PRD 4.3.1）。
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.format(2026, 11, 8, WarType.LEAGUE)
        }
    }

    @Test
    fun `取号入参月份非法抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.nextWarSequence(emptyList(), 2026, 13)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarNaming.nextLeagueRound(emptyList(), 2026, 0)
        }
    }
}
