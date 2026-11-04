package com.cocwar.next.domain.backup

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 备份 ZIP 写出（PRD 7.1 / FR-8.1）。
 *
 * 生成**恰好 4 个条目**：`events.csv` / `members.csv` / `roster.csv` / `meta.json`，
 * 不写目录条目、不写任何其他文件；CSV 一律 UTF-8 带 BOM、`\n` 行尾、RFC 4180 转义。
 *
 * 约定：
 * - [content] 必须带 meta（PRD 7.1 的 meta.json 是导出必备诊断文件；
 *   counts / logicalHash 由 data 层构造后原样写出，Writer 不重复计算）；
 * - **不关闭**调用方的 [output]（SAF / 私有目录流由调用方管理），只 `finish()` + `flush()`。
 */
object BackupWriter {

    const val ENTRY_EVENTS: String = "events.csv"
    const val ENTRY_MEMBERS: String = "members.csv"
    const val ENTRY_ROSTER: String = "roster.csv"
    const val ENTRY_META: String = "meta.json"

    fun write(content: BackupContent, output: OutputStream) {
        val meta = requireNotNull(content.meta) {
            "导出备份必须提供 meta（PRD 7.1）：counts / logicalHash 应由 data 层构造后传入"
        }
        val zip = ZipOutputStream(output)
        writeEntry(zip, ENTRY_EVENTS, BackupCsvCodec.encodeEvents(content.events))
        writeEntry(zip, ENTRY_MEMBERS, BackupCsvCodec.encodeMembers(content.members))
        writeEntry(zip, ENTRY_ROSTER, BackupCsvCodec.encodeRoster(content.roster))
        writeEntry(zip, ENTRY_META, BackupMetaCodec.encode(meta))
        zip.finish()
        zip.flush()
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}
