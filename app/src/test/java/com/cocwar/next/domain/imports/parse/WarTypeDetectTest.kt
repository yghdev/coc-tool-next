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
    fun `四列旧格式按部落战兼容`() {
        val csv = "成员名,排名,总星数,进攻1摧毁率\n张三,1,2,100"
        assertEquals(WarType.WAR, CsvImportParser.detectType(csv))
    }
}