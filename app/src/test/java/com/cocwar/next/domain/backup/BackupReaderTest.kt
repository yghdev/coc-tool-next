package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * 备份 ZIP 防御式读取（PRD 7.1 / 7.2 / 7.3 / 8.2）。
 *
 * 重点锁住：失败不返回半份 content、重复条目拒绝、缺 events.csv 拒绝、
 * 空 events.csv 拒绝、路径穿越忽略、跨行引用/排序/槽位校验、meta 容错。
 */
class BackupReaderTest {

    private fun read(bytes: ByteArray): BackupParseOutcome =
        BackupReader.read(ByteArrayInputStream(bytes))

    private fun readContent(bytes: ByteArray): BackupContent {
        val outcome = read(bytes)
        assertTrue("应为 Success，实际：$outcome", outcome is BackupParseOutcome.Success)
        return (outcome as BackupParseOutcome.Success).content
    }

    private fun failure(bytes: ByteArray): BackupParseOutcome.Failure {
        val outcome = read(bytes)
        assertTrue("应为 Failure，实际：$outcome", outcome is BackupParseOutcome.Failure)
        return outcome as BackupParseOutcome.Failure
    }

    private fun eventsEntry(): Pair<String, ByteArray> =
        BackupWriter.ENTRY_EVENTS to BackupTestData.csvBytes(BackupCsvCodec.encodeEvents(listOf(BackupTestData.warEvent())))

    private fun membersEntry(): Pair<String, ByteArray> =
        BackupWriter.ENTRY_MEMBERS to BackupTestData.csvBytes(
            BackupCsvCodec.encodeMembers(listOf(BackupTestData.warMember())),
        )

    private fun rosterEntry(): Pair<String, ByteArray> =
        BackupWriter.ENTRY_ROSTER to BackupTestData.csvBytes(
            BackupCsvCodec.encodeRoster(listOf(BackupTestData.rosterRow())),
        )

    // ------------------------------------------------------------------
    // ZIP 结构（PRD 7.1）
    // ------------------------------------------------------------------

    @Test
    fun `非ZIP数据 返回NOT_ZIP`() {
        assertEquals(BackupFailureReason.NOT_ZIP, failure("this is not a zip".toByteArray()).reason)
    }

    @Test
    fun `空ZIP没有条目 返回NOT_ZIP`() {
        val output = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { it.finish() }

        assertEquals(BackupFailureReason.NOT_ZIP, failure(output.toByteArray()).reason)
    }

    @Test
    fun `缺少events点csv 拒绝并提示不是本工具备份`() {
        val bytes = BackupTestData.zipOf(membersEntry(), rosterEntry())
        val result = failure(bytes)

        assertEquals(BackupFailureReason.MISSING_EVENTS_CSV, result.reason)
        assertTrue(result.message.contains("events.csv"))
    }

    @Test
    fun `缺少members与roster 允许 按空处理`() {
        val content = readContent(BackupTestData.zipOf(eventsEntry()))

        assertEquals(1, content.events.size)
        assertTrue(content.members.isEmpty())
        assertTrue(content.roster.isEmpty())
    }

    @Test
    fun `重复目标条目 返回DUPLICATE_ENTRY`() {
        // Java ZipOutputStream 拒绝写入重名条目，用 rawZip 构造外部工具的「重复文件」备份。
        val bytes = BackupTestData.rawZip(listOf(eventsEntry(), eventsEntry()))

        assertEquals(BackupFailureReason.DUPLICATE_ENTRY, failure(bytes).reason)
    }

    @Test
    fun `events只有表头 返回EMPTY_EVENTS_CSV`() {
        val bytes = BackupTestData.zipOf(
            BackupWriter.ENTRY_EVENTS to BackupTestData.csvBytes("\uFEFF${BackupTestData.EVENTS_HEADER}\n"),
        )

        assertEquals(BackupFailureReason.EMPTY_EVENTS_CSV, failure(bytes).reason)
    }

    @Test
    fun `路径穿越条目被忽略 不影响合法内容`() {
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            "../evil.csv" to BackupTestData.csvBytes("evil"),
            "dir/members.csv" to membersEntry().second,
            "roster.csv" to rosterEntry().second,
        )

        val content = readContent(bytes)

        assertEquals(1, content.events.size)
        assertTrue("带目录的 members.csv 必须被忽略", content.members.isEmpty())
        assertEquals(1, content.roster.size)
    }

    @Test
    fun `条目过大 返回ZIP_TOO_LARGE`() {
        val bytes = BackupTestData.zipOf(eventsEntry())

        val outcome = BackupReader.read(ByteArrayInputStream(bytes), maxEntryBytes = 16L, maxTotalBytes = 1024L)

        assertTrue(outcome is BackupParseOutcome.Failure)
        assertEquals(BackupFailureReason.ZIP_TOO_LARGE, (outcome as BackupParseOutcome.Failure).reason)
    }

    @Test
    fun `累计过大 返回ZIP_TOO_LARGE`() {
        val bytes = BackupTestData.zipOf(eventsEntry(), membersEntry(), rosterEntry())

        val outcome = BackupReader.read(ByteArrayInputStream(bytes), maxEntryBytes = 100_000L, maxTotalBytes = 32L)

        assertTrue(outcome is BackupParseOutcome.Failure)
        assertEquals(BackupFailureReason.ZIP_TOO_LARGE, (outcome as BackupParseOutcome.Failure).reason)
    }

    // ------------------------------------------------------------------
    // CSV 内容校验（PRD 7.2 / 8.2）
    // ------------------------------------------------------------------

    @Test
    fun `events格式非法 CSV 返回INVALID_CSV`() {
        val bytes = BackupTestData.zipOf(
            BackupWriter.ENTRY_EVENTS to BackupTestData.csvBytes("evt,名称,war,0,abc,87.5%,0,1\n"),
        )

        assertEquals(BackupFailureReason.INVALID_CSV, failure(bytes).reason)
    }

    @Test
    fun `events事件ID重复 返回INVALID_CSV`() {
        val duplicateRows = BackupCsvCodec.encodeEvents(
            listOf(BackupTestData.warEvent(eventKey = "dup"), BackupTestData.warEvent(eventKey = "dup")),
        )
        val bytes = BackupTestData.zipOf(
            BackupWriter.ENTRY_EVENTS to BackupTestData.csvBytes(duplicateRows),
        )

        assertEquals(BackupFailureReason.INVALID_CSV, failure(bytes).reason)
    }

    @Test
    fun `成员引用不存在的事件 返回INVALID_CSV`() {
        val members = BackupCsvCodec.encodeMembers(
            listOf(BackupTestData.warMember(eventKey = "missing-event")),
        )
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_MEMBERS to BackupTestData.csvBytes(members),
        )

        val result = failure(bytes)
        assertEquals(BackupFailureReason.INVALID_CSV, result.reason)
        assertTrue(result.message.contains("不存在的事件ID"))
    }

    @Test
    fun `同场rank重复 返回INVALID_CSV`() {
        val members = BackupCsvCodec.encodeMembers(
            listOf(
                BackupTestData.warMember(rank = 1, playerName = "甲"),
                BackupTestData.warMember(rank = 1, playerName = "乙"),
            ),
        )
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_MEMBERS to BackupTestData.csvBytes(members),
        )

        assertEquals(BackupFailureReason.INVALID_CSV, failure(bytes).reason)
    }

    @Test
    fun `部落战成员缺第二刀 返回INVALID_CSV`() {
        val members = BackupCsvCodec.encodeMembers(
            listOf(BackupTestData.warMember(attack2 = null)),
        )
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_MEMBERS to BackupTestData.csvBytes(members),
        )

        assertEquals(BackupFailureReason.INVALID_CSV, failure(bytes).reason)
    }

    @Test
    fun `联赛成员带第二刀 返回INVALID_CSV`() {
        val leagueEvents = BackupCsvCodec.encodeEvents(listOf(BackupTestData.leagueEvent()))
        val members = BackupCsvCodec.encodeMembers(
            listOf(
                BackupTestData.leagueMember().copy(
                    attack2 = BackupAttackRow(destruction = 50, opponentRank = null, rawStars = null),
                ),
            ),
        )
        val bytes = BackupTestData.zipOf(
            BackupWriter.ENTRY_EVENTS to BackupTestData.csvBytes(leagueEvents),
            BackupWriter.ENTRY_MEMBERS to BackupTestData.csvBytes(members),
        )

        assertEquals(BackupFailureReason.INVALID_CSV, failure(bytes).reason)
    }

    @Test
    fun `失败时不返回任何content`() {
        val bytes = BackupTestData.zipOf(membersEntry())

        val outcome = read(bytes)

        assertTrue(outcome is BackupParseOutcome.Failure)
        assertNull("失败路径没有 content 字段可泄漏", (outcome as? BackupParseOutcome.Success)?.content)
    }

    // ------------------------------------------------------------------
    // meta 容错与提示（PRD 7.3）
    // ------------------------------------------------------------------

    @Test
    fun `meta缺失 允许导入 meta为null`() {
        val content = readContent(BackupTestData.zipOf(eventsEntry(), membersEntry(), rosterEntry()))

        assertNull(content.meta)
    }

    @Test
    fun `meta损坏 允许导入 meta为null`() {
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_META to BackupTestData.csvBytes("{not valid json"),
        )

        assertNull(readContent(bytes).meta)
    }

    @Test
    fun `meta counts不一致 只给warning`() {
        val badMeta = BackupMeta(
            formatVersion = 1,
            counts = BackupCounts(events = 99, members = 99, roster = 99),
        )
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_META to BackupTestData.csvBytes(BackupMetaCodec.encode(badMeta)),
        )

        val outcome = read(bytes)
        assertTrue(outcome is BackupParseOutcome.Success)
        val success = outcome as BackupParseOutcome.Success
        assertTrue(
            "应提示 counts 不一致：${success.warnings}",
            success.warnings.any { "counts" in it },
        )
    }

    @Test
    fun `formatVersion高于当前 仍成功并给出显著提示`() {
        val highVersionMeta = BackupMeta(formatVersion = 9)
        val bytes = BackupTestData.zipOf(
            eventsEntry(),
            BackupWriter.ENTRY_META to BackupTestData.csvBytes(BackupMetaCodec.encode(highVersionMeta)),
        )

        val content = readContent(bytes)
        assertNotNull(content.formatVersionWarning)
        assertTrue(content.formatVersionWarning!!.contains("9"))
        assertEquals(WarType.WAR, content.events.single().type)
    }

    @Test
    fun `meta完整 解析出counts与hash`() {
        val original = BackupTestData.content()
        val output = ByteArrayOutputStream()
        BackupWriter.write(original, output)

        val content = readContent(output.toByteArray())

        assertEquals(original.meta, content.meta)
    }
}
