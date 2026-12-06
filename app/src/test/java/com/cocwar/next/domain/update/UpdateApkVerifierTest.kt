package com.cocwar.next.domain.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * 安装包校验测试（PRD FR-13.2、RL-19）：四道校验任何一道不过都必须拦下，
 * 因为把未校验的包交给安装器会直接毁掉用户唯一的一份数据。
 */
class UpdateApkVerifierTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `四项全对才通过`() {
        val file = writeApk("hello")
        val result = UpdateApkVerifier.verify(file, manifestFor(file), PACKAGE, 33)
        assertEquals(ApkVerification.Passed, result)
    }

    @Test
    fun `大小不符被拦下`() {
        val file = writeApk("hello")
        val manifest = manifestFor(file).copy(sizeBytes = 1L)
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.SIZE),
            UpdateApkVerifier.verify(file, manifest, PACKAGE, 33),
        )
    }

    @Test
    fun `摘要不符被拦下`() {
        val file = writeApk("hello")
        val manifest = manifestFor(file).copy(sha256 = "0".repeat(64))
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.SHA256),
            UpdateApkVerifier.verify(file, manifest, PACKAGE, 33),
        )
    }

    @Test
    fun `包名不符被拦下`() {
        val file = writeApk("hello")
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.PACKAGE),
            UpdateApkVerifier.verify(file, manifestFor(file), "com.evil.app", 33),
        )
    }

    @Test
    fun `版本号不符被拦下`() {
        val file = writeApk("hello")
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.VERSION_CODE),
            UpdateApkVerifier.verify(file, manifestFor(file), PACKAGE, 34),
        )
    }

    @Test
    fun `读不出包信息时按包名不符处理`() {
        val file = writeApk("hello")
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.PACKAGE),
            UpdateApkVerifier.verify(file, manifestFor(file), null, null),
        )
    }

    @Test
    fun `摘要与 sha256sum 工具一致`() {
        // "abc" 的 SHA-256 是公开值，用来锁住编码（小写十六进制）不被改坏。
        val file = writeApk("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateApkVerifier.sha256(file),
        )
    }

    @Test
    fun `文件不存在时判为大小不符`() {
        val missing = File(temporaryFolder.root, "missing.apk")
        assertEquals(
            ApkVerification.Failed(ApkVerifyFailure.SIZE),
            UpdateApkVerifier.verify(missing, manifestForSize(1024L), PACKAGE, 33),
        )
    }

    private fun writeApk(content: String): File {
        val file = temporaryFolder.newFile("zhanbu.apk")
        file.writeText(content)
        return file
    }

    private fun manifestForSize(size: Long) = UpdateManifest(
        versionCode = 33,
        versionName = "0.13.0-beta.1",
        publishedAt = null,
        notes = null,
        notesUrl = null,
        apkUrl = "https://example.com/zhanbu.apk",
        sizeBytes = size,
        sha256 = "0".repeat(64),
    )

    private fun manifestFor(file: File) = UpdateManifest(
        versionCode = 33,
        versionName = "0.13.0-beta.1",
        publishedAt = null,
        notes = null,
        notesUrl = null,
        apkUrl = "https://example.com/zhanbu.apk",
        sizeBytes = file.length(),
        sha256 = UpdateApkVerifier.sha256(file),
    )

    private companion object {
        const val PACKAGE = "com.cocwar.next"
    }
}
