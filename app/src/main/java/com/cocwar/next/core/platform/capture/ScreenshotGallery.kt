package com.cocwar.next.core.platform.capture

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 一张已保存的截图（PRD FR-11.5 截图图库）。 */
data class ScreenshotEntry(
    val fileName: String,
    val capturedAtMillis: Long,
    val sizeBytes: Long,
)

/**
 * 截图图库（PRD FR-11.5）。
 *
 * 截图存在**应用私有目录**（`filesDir/screenshots`），不进系统相册：
 * 好处是不需要相册权限、不会被其他应用扫到；代价是用户只能从 App 里看，
 * 因此必须有图库页面，否则「截了但找不到」。
 *
 * 只暴露文件名与元数据；取图片路径由 [absolutePath] 提供，避免把 `File` 泄露给 UI。
 */
interface ScreenshotGallery {

    /** 按时间倒序（最新在前）。 */
    suspend fun list(): List<ScreenshotEntry>

    /** 删除单张；文件不存在视为成功（幂等）。 */
    suspend fun delete(fileName: String)

    /** 给图片加载器用的绝对路径；文件名非法返回 null。 */
    fun absolutePath(fileName: String): String?

    /**
     * 转成可对外授权的 `content://` Uri（FileProvider）。
     *
     * 用途：把私有目录里的截图交给「导入 → 云端识别」或系统分享；
     * 文件名非法或文件不存在时跳过。
     */
    fun urisOf(fileNames: List<String>): List<android.net.Uri>
}

@Singleton
class AndroidScreenshotGallery @Inject constructor(
    @ApplicationContext private val context: Context,
) : ScreenshotGallery {

    override suspend fun list(): List<ScreenshotEntry> = withContext(Dispatchers.IO) {
        val dir = ScreenshotAccessibilityService.screenshotDirectory(context)
        dir.listFiles()
            ?.filter { it.isFile && SUPPORTED_EXTENSIONS.any { ext -> it.name.endsWith(ext, true) } }
            ?.map { file ->
                ScreenshotEntry(
                    fileName = file.name,
                    capturedAtMillis = file.lastModified(),
                    sizeBytes = file.length(),
                )
            }
            ?.sortedByDescending { it.capturedAtMillis }
            .orEmpty()
    }

    override suspend fun delete(fileName: String) {
        withContext(Dispatchers.IO) {
            val dir = ScreenshotAccessibilityService.screenshotDirectory(context)
            runCatching { File(dir, fileName).takeIf { it.isFile }?.delete() }
        }
    }

    override fun urisOf(fileNames: List<String>): List<android.net.Uri> = fileNames.mapNotNull { name ->
        val path = absolutePath(name) ?: return@mapNotNull null
        runCatching {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                File(path),
            )
        }.getOrNull()
    }

    private companion object {
        /** 老版本存 PNG，新版本存 JPEG；两种都要能看图。 */
        val SUPPORTED_EXTENSIONS = listOf(".png", ".jpg", ".jpeg")
    }

    override fun absolutePath(fileName: String): String? {
        // 只允许本目录下的普通文件名，杜绝 `../` 之类路径穿越。
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains("..")) return null
        val dir = ScreenshotAccessibilityService.screenshotDirectory(context)
        return File(dir, fileName).takeIf { it.isFile }?.absolutePath
    }
}
