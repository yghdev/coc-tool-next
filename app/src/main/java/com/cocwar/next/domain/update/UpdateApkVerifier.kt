package com.cocwar.next.domain.update

import java.io.File
import java.security.MessageDigest

/** 安装包校验的失败原因（对应 PRD FR-13.2 的四道校验）。 */
enum class ApkVerifyFailure {
    /** 文件大小与清单不符（多半是下载被截断）。 */
    SIZE,

    /** SHA-256 与清单不符（换包 / 传输损坏）。 */
    SHA256,

    /** 包名不是本应用（装上去就是另一个 App）。 */
    PACKAGE,

    /** versionCode 与清单不符（清单指向了错的包）。 */
    VERSION_CODE,
}

sealed interface ApkVerification {
    data object Passed : ApkVerification

    data class Failed(val reason: ApkVerifyFailure) : ApkVerification
}

/**
 * 安装包校验（PRD FR-13.2）。
 *
 * 四道校验缺一不可：大小 + 摘要挡住「半截包 / 被换过的包」，包名 + versionCode
 * 挡住「清单指错包」。**签名一致性交给系统安装器**——同签名才能覆盖升级，
 * 自己再算一遍证书指纹只会引入第二套真相。
 *
 * 这里的包名 / versionCode 由调用方读出来传进来（Android 的 PackageManager 属于
 * 平台层，不能让 domain 依赖它），纯函数因此可以 JVM 直测。
 */
object UpdateApkVerifier {

    fun verify(
        file: File,
        manifest: UpdateManifest,
        actualPackageName: String?,
        actualVersionCode: Int?,
    ): ApkVerification {
        if (!file.isFile || file.length() != manifest.sizeBytes) {
            return ApkVerification.Failed(ApkVerifyFailure.SIZE)
        }
        if (sha256(file) != manifest.sha256) {
            return ApkVerification.Failed(ApkVerifyFailure.SHA256)
        }
        if (actualPackageName == null || actualVersionCode == null) {
            // 读不出包信息 = 这不是一个能被系统解析的 APK：按包名不符处理。
            return ApkVerification.Failed(ApkVerifyFailure.PACKAGE)
        }
        if (actualPackageName != EXPECTED_PACKAGE) {
            return ApkVerification.Failed(ApkVerifyFailure.PACKAGE)
        }
        if (actualVersionCode != manifest.versionCode) {
            return ApkVerification.Failed(ApkVerifyFailure.VERSION_CODE)
        }
        return ApkVerification.Passed
    }

    /** 分块算摘要：安装包是几 MB，一次读进内存也没问题，但流式更省且能复用。 */
    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    private const val EXPECTED_PACKAGE = "com.cocwar.next"
}
