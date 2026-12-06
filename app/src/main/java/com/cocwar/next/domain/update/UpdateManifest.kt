package com.cocwar.next.domain.update

/**
 * 应用内更新清单（PRD FR-13.5，字段契约冻结：只许加可选字段，不许改语义）。
 *
 * 为什么清单是 JSON 而不是「解析 Releases API」：GitHub 的 API 有速率限制、
 * 字段会变、还会把草稿/预发布混在一起。清单是本仓库自己发布的一份静态文件，
 * 契约由我们自己定，出错时只影响一条更新提示，不影响 App 其它能力。
 *
 * @param versionCode 必填，整数；与 APK 的 versionCode 必须一致，判定新版本只看它
 * @param versionName 必填，只用于展示（不参与比较，避免 0.13.0-beta.1 这类后缀比较出错）
 * @param publishedAt 可空，epoch ms，仅展示
 * @param notes 可空，更新日志纯文本，界面最多展示 6 行
 * @param notesUrl 可空，完整更新日志的外跳地址
 * @param apkUrl 必填，必须是 https
 * @param sizeBytes 必填，正整数；下载后第一道校验
 * @param sha256 必填，64 位小写十六进制；下载后第二道校验
 * @param minSupportedVersionCode 可空；本期恒为 null（不做强制更新），字段先占位
 */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val publishedAt: Long?,
    val notes: String?,
    val notesUrl: String?,
    val apkUrl: String,
    val sizeBytes: Long,
    val sha256: String,
    val minSupportedVersionCode: Int? = null,
) {
    /** 展示用体积（MiB）：界面给量级就够，精确字节数留在清单里。 */
    val sizeMib: Double
        get() = sizeBytes / 1024.0 / 1024.0
}
