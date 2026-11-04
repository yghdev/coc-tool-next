package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.rule.naming.WarNameFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 战报名展示（PRD FR-2.1 / 附录 A）：标准 SAABBCC 名显示「第 N 场」，非标准名原样显示。
 *
 * 说明：本文件位于 `rule.stats` 测试集内，是为了让 M1 冻结契约的回归命令
 * （`--tests "com.cocwar.next.domain.rule.stats.*"`）一并覆盖展示口径；被测对象本身在
 * `domain.rule.naming`。
 */
class WarNameFormatterTest {

    @Test
    fun `部落战标准名显示第N场`() {
        assertEquals("第 1 场", WarNameFormatter.displayName("0261101"))
        assertEquals("第 12 场", WarNameFormatter.displayName("0261212"))
    }

    @Test
    fun `联赛标准名显示第N场`() {
        assertEquals("第 3 场", WarNameFormatter.displayName("1260703"))
        assertEquals("第 7 场", WarNameFormatter.displayName("1260707"))
    }

    @Test
    fun `自定义名原样显示`() {
        assertEquals("友谊赛", WarNameFormatter.displayName("友谊赛"))
        assertEquals("2026 年 11 月部落战", WarNameFormatter.displayName("2026 年 11 月部落战"))
    }

    @Test
    fun `长度不是7位的名字原样显示`() {
        assertEquals("02611011", WarNameFormatter.displayName("02611011"))
        assertEquals("02611", WarNameFormatter.displayName("02611"))
    }

    @Test
    fun `非法标准名解析失败后原样显示`() {
        // 月份 00 非法
        assertEquals("0260001", WarNameFormatter.displayName("0260001"))
        // 联赛序号 8 超上限 7
        assertEquals("1260708", WarNameFormatter.displayName("1260708"))
        // 首字符不是 0 / 1
        assertEquals("2261101", WarNameFormatter.displayName("2261101"))
        // 含非数字
        assertEquals("0A61101", WarNameFormatter.displayName("0A61101"))
    }
}
