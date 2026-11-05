package com.cocwar.next.core.platform

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 启动游戏（PRD FR-11.3）。
 *
 * 《部落冲突》在国内有多个分发渠道，包名不同；按优先级探测，命中第一个能启动的即可。
 * 纯 Android 平台能力放在 `core/platform`，不掺业务判断，UI 只拿结果做提示。
 */
interface GameLauncher {

    /** 本机是否装了任一渠道的 COC。 */
    fun isInstalled(): Boolean

    /**
     * 尝试启动游戏。
     *
     * @return true = 已拉起；false = 未安装或启动失败（由 UI 提示，不抛异常）。
     */
    fun launch(): Boolean
}

@Singleton
class AndroidGameLauncher @Inject constructor(
    @ApplicationContext private val context: Context,
) : GameLauncher {

    override fun isInstalled(): Boolean = firstLaunchIntent() != null

    override fun launch(): Boolean {
        val intent = firstLaunchIntent() ?: return false
        return runCatching {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** 按渠道顺序找第一个可用的启动 Intent（`getLaunchIntentForPackage` 已处理不可启动的情况）。 */
    private fun firstLaunchIntent(): Intent? = pickLaunchIntent { packageName ->
        runCatching { context.packageManager.getLaunchIntentForPackage(packageName) }.getOrNull()
    }

    internal companion object {

        /**
         * 渠道探测的纯逻辑：按 [COC_PACKAGES] 顺序取第一个非空 Intent。
         *
         * 抽成函数是为了能用假探测器测「多渠道优先级」与「全部缺失」，
         * 不依赖真实安装环境（PackageManager 在单测里不可靠）。
         */
        fun pickLaunchIntent(finder: (String) -> Intent?): Intent? =
            COC_PACKAGES.firstNotNullOfOrNull { packageName ->
                runCatching { finder(packageName) }.getOrNull()
            }

        /** PRD FR-11.3 指定的三个包名，顺序即优先级。 */
        val COC_PACKAGES: List<String> = listOf(
            "com.supercell.clashofclans",
            "com.supercell.clashofclans.kunlun",
            "com.tencent.tmgp.supercell.clashofclans",
        )
    }
}
