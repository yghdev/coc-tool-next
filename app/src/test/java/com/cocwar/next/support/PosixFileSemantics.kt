package com.cocwar.next.support

import org.junit.Assume.assumeFalse

/**
 * Windows 开发机上的平台差异守卫（2026-11 开发环境从 WSL 迁到 Windows 后新增）。
 *
 * App 只运行在 Android（Linux 内核）上，这里守的是**依赖库在 Windows JVM 上的语义差异**，
 * 不是产品逻辑差异：
 *
 * `androidx.core.content.FileProvider` 判断文件是否落在授权目录内时用「根目录 + `/`」做前缀匹配，
 * Windows 的 `\` 分隔符永远匹配不上，`getUriForFile` 直接失败。
 *
 * 历史说明：`androidx.datastore` 曾因 `File.renameTo`（NTFS 不能覆盖已存在文件）在同一 DataStore
 * 第二次写盘时失败；已升级到 1.3.0（`SDK_INT >= 26` 走 `Files.move(ATOMIC_MOVE, REPLACE_EXISTING)`）
 * 并把持久化测试改跑 Robolectric `sdk = 35`，不再需要跳过。
 */
internal val isWindowsJvm: Boolean =
    System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

/** Windows JVM 上无法复现的平台语义：跳过而不是伪装通过。 */
internal fun assumePosixFileSemantics(reason: String) {
    assumeFalse("Windows JVM 不支持该平台语义（$reason）；该用例在 Linux / CI 上执行", isWindowsJvm)
}
