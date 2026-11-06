package com.cocwar.next.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 异常数据不阻断导入（PRD 第 10 章）：坏的那一场整场跳过，其余照常导入。
 *
 * 为什么整场跳过：半场数据会让参战率、场均星数等口径失真（RULES 6.3）。
 */
class BackupSkipAnomalyTest {

    @Test
    fun `event with a broken member row is skipped while others import`() {
        val zip = zipOf(
            "meta.json" to """{"formatVersion":2,"app":"coc-war-tool","exportedAt":1790300000000}""",
            "events.csv" to """
                事件ID,事件名,类型,轮次,总星数,总摧毁率,是否样例,创建时间
                war_ok1,第1场,war,0,6,100.0%,0,1790000000000
                war_bad,第2场,war,0,6,100.0%,0,1790100000000
                war_ok2,第3场,war,0,5,90.0%,0,1790200000000
            """.trimIndent(),
            "members.csv" to """
                事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
                war_ok1,1,甲,member,3,100,100,1,2
                war_bad,1,乙,member,3,100,,1,
                war_ok2,1,丙,member,3,100,80,1,2
            """.trimIndent(),
        )

        val outcome = BackupReader.read(zip.inputStream())

        assertTrue("应当读入成功，实际 $outcome", outcome is BackupParseOutcome.Success)
        val content = (outcome as BackupParseOutcome.Success).content
        assertEquals(listOf("war_ok1", "war_ok2"), content.events.map { it.eventKey })
        assertEquals(2, content.members.size)
        assertEquals(1, content.skippedEvents.size)
        val skipped = content.skippedEvents.single()
        assertEquals("war_bad", skipped.eventKey)
        assertEquals("第2场", skipped.eventName)
        assertTrue("原因要能说清，实际 ${skipped.reason}", skipped.reason.contains("进攻槽位"))
    }

    @Test
    fun `event without members is skipped`() {
        val zip = zipOf(
            "meta.json" to """{"formatVersion":2,"app":"coc-war-tool","exportedAt":1790300000000}""",
            "events.csv" to """
                事件ID,事件名,类型,轮次,总星数,总摧毁率,是否样例,创建时间
                war_ok,第1场,war,0,6,100.0%,0,1790000000000
                war_empty,第2场,war,0,0,0.0%,0,1790100000000
            """.trimIndent(),
            "members.csv" to """
                事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号
                war_ok,1,甲,member,3,100,100,1,2
            """.trimIndent(),
        )

        val content = (BackupReader.read(zip.inputStream()) as BackupParseOutcome.Success).content

        assertEquals(listOf("war_ok"), content.events.map { it.eventKey })
        assertEquals("该场没有任何成员数据", content.skippedEvents.single().reason)
    }

    @Test
    fun `historical backup imports without skipping anything`() {
        val bytes = requireNotNull(javaClass.classLoader!!.getResourceAsStream("historical_v3.zip")).readBytes()
        val content = (BackupReader.read(bytes.inputStream()) as BackupParseOutcome.Success).content

        assertEquals("历史备份应当全部可导入", 0, content.skippedEvents.size)
        assertEquals(59, content.events.size)
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
