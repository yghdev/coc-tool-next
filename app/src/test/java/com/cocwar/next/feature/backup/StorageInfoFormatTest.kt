package com.cocwar.next.feature.backup

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 本机占用格式化（PRD FR-8.7）：B 为整数，KB/MB/GB 保留 1 位小数、Locale 无关。
 */
class StorageInfoFormatTest {

    @Test
    fun `zero bytes renders as 0 B`() {
        assertEquals("0 B", StorageInfoFormat.formatBytes(0L))
    }

    @Test
    fun `999 bytes stays in bytes`() {
        assertEquals("999 B", StorageInfoFormat.formatBytes(999L))
    }

    @Test
    fun `1023 bytes is still bytes`() {
        assertEquals("1023 B", StorageInfoFormat.formatBytes(1023L))
    }

    @Test
    fun `exactly one kilobyte keeps one decimal`() {
        assertEquals("1.0 KB", StorageInfoFormat.formatBytes(1024L))
    }

    @Test
    fun `1536 bytes renders 1 point 5 KB`() {
        assertEquals("1.5 KB", StorageInfoFormat.formatBytes(1536L))
    }

    @Test
    fun `one megabyte renders in MB`() {
        assertEquals("1.0 MB", StorageInfoFormat.formatBytes(1024L * 1024L))
    }

    @Test
    fun `1 point 5 MB renders one decimal`() {
        assertEquals("1.5 MB", StorageInfoFormat.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `gigabyte range renders in GB`() {
        assertEquals("2.0 GB", StorageInfoFormat.formatBytes(2L * 1024L * 1024L * 1024L))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `negative bytes are rejected`() {
        StorageInfoFormat.formatBytes(-1L)
    }
}
