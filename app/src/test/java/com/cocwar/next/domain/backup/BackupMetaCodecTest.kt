package com.cocwar.next.domain.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * meta.json 编解码（PRD 7.3）。
 *
 * meta 是纯诊断信息：缺失/损坏/字段缺失都不影响还原；`formatVersion` 缺失或非数字按 1。
 */
class BackupMetaCodecTest {

    @Test
    fun `完整meta encode与decode往返相等`() {
        val meta = BackupTestData.meta(BackupTestData.content())

        val decoded = BackupMetaCodec.decodeOrNull(BackupMetaCodec.encode(meta))

        assertEquals(meta, decoded)
        assertEquals(1, decoded?.formatVersion)
        assertEquals(2, decoded?.counts?.events)
        assertEquals(BackupTestData.NOW, decoded?.exportedAt)
        assertEquals(meta.logicalHash, decoded?.logicalHash)
    }

    @Test
    fun `损坏或非对象 返回null`() {
        assertNull(BackupMetaCodec.decodeOrNull(""))
        assertNull(BackupMetaCodec.decodeOrNull("   "))
        assertNull(BackupMetaCodec.decodeOrNull("not json"))
        assertNull(BackupMetaCodec.decodeOrNull("{"))
        assertNull(BackupMetaCodec.decodeOrNull("[1,2,3]"))
        assertNull(BackupMetaCodec.decodeOrNull("\"just a string\""))
        assertNull(BackupMetaCodec.decodeOrNull("null"))
    }

    @Test
    fun `空对象没有任何已知字段 返回null`() {
        assertNull(BackupMetaCodec.decodeOrNull("{}"))
    }

    @Test
    fun `formatVersion缺失 按1处理`() {
        val decoded = BackupMetaCodec.decodeOrNull("{\"exportedAt\":1764000000000}")

        assertEquals(1, decoded?.formatVersion)
        assertEquals(1_764_000_000_000L, decoded?.exportedAt)
    }

    @Test
    fun `formatVersion非数字 按1处理`() {
        assertEquals(1, BackupMetaCodec.decodeOrNull("{\"formatVersion\":\"x\"}")?.formatVersion)
        assertEquals(1, BackupMetaCodec.decodeOrNull("{\"formatVersion\":null}")?.formatVersion)
    }

    @Test
    fun `formatVersion大于当前版本 原样保留`() {
        val decoded = BackupMetaCodec.decodeOrNull("{\"formatVersion\":9}")

        assertEquals(9, decoded?.formatVersion)
    }

    @Test
    fun `counts字段完整才解析 缺失则counts为null`() {
        assertEquals(
            BackupCounts(events = 1, members = 2, roster = 3),
            BackupMetaCodec.decodeOrNull("{\"counts\":{\"events\":1,\"members\":2,\"roster\":3}}")?.counts,
        )
        assertNull(BackupMetaCodec.decodeOrNull("{\"counts\":{\"events\":1}}")?.counts)
        assertNull(BackupMetaCodec.decodeOrNull("{\"counts\":\"bad\"}")?.counts)
    }

    @Test
    fun `未知字段忽略 字符串字段只接受字符串`() {
        val decoded = BackupMetaCodec.decodeOrNull(
            "{\"formatVersion\":1,\"future\":true,\"app\":\"coc-war-tool\",\"appVersion\":42}",
        )

        assertEquals("coc-war-tool", decoded?.app)
        assertNull("非字符串的 appVersion 按缺失处理", decoded?.appVersion)
    }

    @Test
    fun `encode输出可直接被decode且不含BOM`() {
        val text = BackupMetaCodec.encode(BackupTestData.meta(BackupTestData.content()))

        assertEquals(false, text.startsWith("\uFEFF"))
        assertEquals(1, BackupMetaCodec.decodeOrNull("\uFEFF$text")?.formatVersion)
    }
}
