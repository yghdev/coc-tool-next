package com.cocwar.next.feature.imports

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns

/** 文件通道读取结果（SAF 选中的 `.csv` / `.txt`，UTF-8）。 */
sealed interface ImportFileRead {

    data class Success(val fileName: String, val text: String) : ImportFileRead

    data object Failure : ImportFileRead
}

/**
 * CSV 文件通道：只负责把 [Uri] 读成 UTF-8 文本，不做任何解析（PRD FR-1.1）。
 *
 * 设 2 MiB 上限：战报 CSV 是几十行的小文件，超大文件更像选错文件而不是真实输入。
 */
internal object ImportFileReader {

    private const val MAX_BYTES: Int = 2 * 1024 * 1024

    private const val FALLBACK_NAME: String = "CSV"

    fun read(contentResolver: ContentResolver, uri: Uri): ImportFileRead = try {
        val bytes = contentResolver.openInputStream(uri)?.use(::readLimitedBytes)
        when {
            bytes == null -> ImportFileRead.Failure
            bytes.size > MAX_BYTES -> ImportFileRead.Failure
            else -> ImportFileRead.Success(
                fileName = fileNameOf(contentResolver, uri),
                text = String(bytes, Charsets.UTF_8),
            )
        }
    } catch (e: Exception) {
        ImportFileRead.Failure
    }

    private fun readLimitedBytes(input: java.io.InputStream): ByteArray {
        val buffer = ByteArray(MAX_BYTES + 1)
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read < 0) break
            total += read
        }
        return buffer.copyOf(total)
    }

    private fun fileNameOf(contentResolver: ContentResolver, uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    val name = cursor.getString(index)?.takeIf { it.isNotBlank() }
                    if (name != null) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: FALLBACK_NAME
    }
}
