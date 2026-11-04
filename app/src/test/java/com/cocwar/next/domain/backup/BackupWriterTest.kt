package com.cocwar.next.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * 备份 ZIP 的写出（PRD 7.1 / FR-8.1）。
 */
class BackupWriterTest {

    private fun write(content: BackupContent): ByteArray {
        val output = ByteArrayOutputStream()
        BackupWriter.write(content, output)
        return output.toByteArray()
    }

    @Test
    fun `写出恰好四个条目 不多不少`() {
        val entries = BackupTestData.unzip(write(BackupTestData.content()))

        assertEquals(
            listOf("events.csv", "members.csv", "roster.csv", "meta.json"),
            entries.map { it.first },
        )
    }

    @Test
    fun `CSV条目以UTF8 BOM开头 且行尾使用LF`() {
        val entries = BackupTestData.unzip(write(BackupTestData.content()))
        val eventsText = entries.first { it.first == "events.csv" }.second.toString(Charsets.UTF_8)

        assertEquals("\uFEFF", eventsText.take(1))
        assertTrue(eventsText.contains("\n"))
        assertEquals(false, eventsText.contains("\r\n"))
    }

    @Test
    fun `meta 必填 否则拒绝写出`() {
        val content = BackupTestData.content().copy(meta = null)

        assertThrows(IllegalArgumentException::class.java) {
            write(content)
        }
        assertNull(content.meta)
    }

    @Test
    fun `不关闭调用方输出流`() {
        var closed = false
        val output = object : ByteArrayOutputStream() {
            override fun close() {
                closed = true
                super.close()
            }
        }

        BackupWriter.write(BackupTestData.content(), output)

        assertEquals("Writer 不得关闭调用方的 SAF/私有流", false, closed)
        assertTrue(output.size() > 0)
    }

    @Test
    fun `空成员与空花名册仍写出只有表头的CSV`() {
        val content = BackupTestData.content().let { base ->
            val empty = base.copy(members = emptyList(), roster = emptyList(), meta = null)
            empty.copy(meta = BackupTestData.meta(empty))
        }

        val entries = BackupTestData.unzip(write(content))
        val membersText = entries.first { it.first == "members.csv" }.second.toString(Charsets.UTF_8)
        val rosterText = entries.first { it.first == "roster.csv" }.second.toString(Charsets.UTF_8)

        assertEquals(
            "\uFEFF${BackupTestData.MEMBERS_HEADER}\n",
            membersText,
        )
        assertEquals(
            "\uFEFF${BackupTestData.ROSTER_HEADER}\n",
            rosterText,
        )
    }

    @Test
    fun `writer到reader 内容往返相等`() {
        val original = BackupTestData.content()
        val bytes = write(original)

        val outcome = BackupReader.read(ByteArrayInputStream(bytes))

        assertTrue("应为 Success：$outcome", outcome is BackupParseOutcome.Success)
        val content = (outcome as BackupParseOutcome.Success).content
        assertEquals(original.events, content.events)
        assertEquals(original.members, content.members)
        assertEquals(original.roster, content.roster)
        assertEquals(original.meta, content.meta)
        assertNull(content.formatVersionWarning)
        assertTrue(outcome.warnings.isEmpty())
    }
}
