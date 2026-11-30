package com.cocwar.next.core.platform.capture

import android.content.Context
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 上传行溯源图的文件目录（PRD FR-7.7）。
 *
 * 与截图图库分目录：截图是原始输入，溯源图是识别产物，生命周期不同
 * （删批次要删溯源图，但原图可能还要留着重新识别）。
 */
interface TraceStore {

    /** 目录（不存在时创建）；编码落盘用。 */
    fun directory(): File

    /** 文件名对应的绝对路径；不存在返回 null。 */
    fun absolutePath(fileName: String): String?

    /** 删除单个文件；不存在视为成功（幂等）。 */
    fun delete(fileName: String)

    /** 转成可对外授权的 `content://` Uri（分享用）；文件不存在返回 null。 */
    fun uriOf(fileName: String): android.net.Uri?
}

@Singleton
class AndroidTraceStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : TraceStore {

    override fun directory(): File = File(context.filesDir, DIRECTORY_NAME).apply { mkdirs() }

    override fun absolutePath(fileName: String): String? {
        if (!isSafe(fileName)) return null
        return File(directory(), fileName).takeIf { it.isFile }?.absolutePath
    }

    override fun delete(fileName: String) {
        if (!isSafe(fileName)) return
        runCatching { File(directory(), fileName).takeIf { it.isFile }?.delete() }
    }

    override fun uriOf(fileName: String): android.net.Uri? {
        // 与 absolutePath / delete 保持同一道防线：对外授权 content:// 之前必须挡住 `../`。
        if (!isSafe(fileName)) return null
        val file = File(directory(), fileName).takeIf { it.isFile } ?: return null
        return runCatching {
            FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
        }.getOrNull()
    }

    /** 只认简单文件名：杜绝 `../` 之类的路径穿越。 */
    private fun isSafe(fileName: String): Boolean =
        fileName.isNotEmpty() && !fileName.contains('/') && !fileName.contains('\\') &&
            !fileName.contains("..")

    companion object {
        /** 相对 `filesDir` 的子目录名。 */
        const val DIRECTORY_NAME: String = "traces"

        private const val FILE_PROVIDER_SUFFIX: String = ".fileprovider"
    }
}
