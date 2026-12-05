package com.cocwar.next.domain.imports.parse

import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Test

class WarTypeDetectTest {

    @Test
    fun `第二次进攻有数据时判为部落战`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "张三,1,4,100,90,1,2"
        assertEquals(WarType.WAR, CsvImportParser.detectType(csv))
    }

    @Test
    fun `只有单刀列时判为联赛`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "张三,1,2,100,,,"
        assertEquals(WarType.LEAGUE, CsvImportParser.detectType(csv))
    }

    @Test
    fun `总星数超过三判为部落战`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率\n" +
            "张三,1,5,100"
        assertEquals(WarType.WAR, CsvImportParser.detectType(csv))
    }

    @Test
    fun `显式 TYPE 标记优先`() {
        val csv = "TYPE=LEAGUE\n成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率\n张三,1,2,100,90"
        assertEquals(WarType.LEAGUE, CsvImportParser.detectType(csv))
    }

    @Test
    fun `联赛CSV 第2刀写-1 判为联赛`() {
        // OCR 通道对缺失的第 2 刀写 -1：旧实现把「非空」当成打了第二刀，
        // 于是联赛战报被判成部落战，接着在第 5 列上撞「联赛只能有 1 次进攻」。
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "张三,1,2,100,-1,7,-1\n" +
            "李四,2,1,80,-1,9,-1"
        assertEquals(WarType.LEAGUE, CsvImportParser.detectType(csv))
    }

    @Test
    fun `第二刀写0 不判成部落战 交回用户当前选择`() {
        // 0 是「有槽位但没打」：部落战进行中每行都可能是 0，联赛的外部 AI 输出
        // 也常写 0。两边都说得通时不猜（PRD FR-9.1「宁可让用户点一下」）。
        val csv = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号\n" +
            "张三,1,2,100,0,7,0\n" +
            "李四,2,1,80,0,9,0"
        assertEquals(WarType.LEAGUE, CsvImportParser.detectType(csv, fallback = WarType.LEAGUE))
        assertEquals(WarType.WAR, CsvImportParser.detectType(csv, fallback = WarType.WAR))
    }

    @Test
    fun `四列旧格式按部落战兼容`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率\n张三,1,2,100"
        assertEquals(WarType.WAR, CsvImportParser.detectType(csv))
    }
}