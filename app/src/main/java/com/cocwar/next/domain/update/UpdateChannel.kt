package com.cocwar.next.domain.update

/**
 * 更新渠道（PRD FR-13.6）。
 *
 * 只有两条：稳定版只收正式版，预览版额外包含 beta。为什么不做「灰度 / 分渠道百分比」：
 * 本产品是单人自用，灰度没有样本可言，只会让「为什么我收不到」变成新的困惑。
 *
 * @param wireValue 存进偏好与日志的稳定标识，**改名会让已有偏好失效**
 * @param manifestFileName 该渠道的清单文件名（两份清单结构完全相同，见 FR-13.5）
 */
enum class UpdateChannel(
    val wireValue: String,
    val manifestFileName: String,
) {
    /** 稳定版：只提示正式版。 */
    STABLE("stable", "update.json"),

    /** 预览版：正式版 + beta 一起提示。 */
    BETA("beta", "update-beta.json"),
    ;

    companion object {

        /** 存值 → 渠道；未设置过或值损坏返回 null（表示「跟随安装包」，见 [defaultFor]）。 */
        fun fromWireValue(raw: String?): UpdateChannel? =
            entries.firstOrNull { it.wireValue == raw }

        /**
         * 默认渠道 = **跟随安装包**。
         *
         * 装的是预览版就默认收预览版更新，装的是正式版就只收正式版——这是大厂应用的通行做法：
         * 渠道默认值与「你在用哪个渠道」一致，用户不需要先去设置里挑一次才收得到更新。
         */
        fun defaultFor(versionName: String): UpdateChannel =
            if (isPreRelease(versionName)) BETA else STABLE

        /**
         * 版本号是否带预发布标记。
         *
         * 只看后缀标记而不是「字符串比较」：0.13.0-beta.1 vs 0.13.0 谁大谁小不该靠字符串猜，
         * 这里只回答「这是不是预览版」，用来定默认渠道。
         */
        fun isPreRelease(versionName: String): Boolean {
            val lowered = versionName.lowercase()
            return PRE_RELEASE_MARKERS.any { marker -> lowered.contains(marker) }
        }

        private val PRE_RELEASE_MARKERS = listOf("-beta", "-alpha", "-rc", "-preview", "-dev")
    }
}

/**
 * 两份更新清单的地址（PRD FR-13.5 / 12.2）。
 *
 * 为什么是**固定 tag `update`** 而不是 `releases/latest`：
 * 本仓库当前所有发行版都带 prerelease 标记，而 GitHub 的 `latest` 只指向最新**正式版**——
 * 一个正式版都没有时它直接 404，自动检查会永远失败。固定 tag 的资产地址则不受影响，
 * 每次发版覆盖上传即可，且客户端不需要改代码。
 */
object UpdateManifestUrls {

    /** 固定 tag `update` 下的资产目录。 */
    const val BASE = "https://github.com/yghdev/coc-tool-next/releases/download/update/"

    /** 渠道 → 清单完整地址。 */
    fun of(channel: UpdateChannel): String = BASE + channel.manifestFileName
}
