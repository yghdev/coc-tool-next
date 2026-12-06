package com.cocwar.next.core.platform.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 把下载好的 APK 交给系统安装器（PRD FR-13.3）。
 *
 * 这里做三件事，且只做这三件：
 * 1. 查「安装未知应用」是否已允许（Android 8+ 需要，`REQUEST_INSTALL_PACKAGES` 只是声明）；
 * 2. 未允许时拉起系统授权页，让用户自己开——App 无权替他开；
 * 3. 已允许时用 `ACTION_VIEW` + FileProvider 的 `content://` 拉系统安装器。
 *
 * **绝不静默安装**：不用 `PackageInstaller` 的静默通道、不申请系统签名权限。
 * 「装不装、要不要覆盖」这个决定属于用户，也属于系统。
 */
@Singleton
class ApkInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** 当前能否直接拉起安装器。 */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** 打开「安装未知应用」授权页（用户回到 App 后再点一次安装即可）。 */
    fun openInstallPermissionSettings(): Boolean = runCatching {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:" + context.packageName),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /**
     * 拉起系统安装器。
     *
     * @return false = 系统安装器拉不起来（极少数 ROM 或用户禁用），调用方给「打开浏览器下载」兜底
     */
    fun install(apkFile: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    /** 用系统浏览器打开更新日志 / 兜底下载页——本 App 不建立连接（PRD 8.5 外跳口径）。 */
    fun openInBrowser(url: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    companion object {
        /** APK 的 MIME：系统安装器只认这一个。 */
        const val APK_MIME = "application/vnd.android.package-archive"
    }
}
