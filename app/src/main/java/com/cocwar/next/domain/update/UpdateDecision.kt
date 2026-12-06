package com.cocwar.next.domain.update

/** 检查更新的触发方式：自动检查要让着「跳过此版本」，手动检查永远给结论。 */
enum class UpdateTrigger {
    /** 冷启动/进前台时的静默检查。 */
    AUTO,

    /** 用户在设置页点「版本」行。 */
    MANUAL,
}

/** 一次检查该给出什么结论（纯函数，可 100% JVM 单测）。 */
sealed interface UpdateDecision {

    /** 已经是最新（或不比本机新）。 */
    data object UpToDate : UpdateDecision

    /** 有新版本，但用户对该版本点过「跳过此版本」，且这次是自动检查。 */
    data object Skipped : UpdateDecision

    /** 有新版本，应该提示。 */
    data class Available(val manifest: UpdateManifest) : UpdateDecision
}

/**
 * 版本判定（PRD FR-13.1）。
 *
 * **只比 `versionCode`**：`versionName` 是给人看的（`0.13.0-beta.1` 这类后缀
 * 按字符串比大小必然出错），系统装包时也只认 versionCode。两边不一致时
 * 以 versionCode 为准——这正是 Android 自己的规则。
 */
object UpdateDecider {

    fun decide(
        manifest: UpdateManifest,
        currentVersionCode: Int,
        skippedVersionCode: Int?,
        trigger: UpdateTrigger,
    ): UpdateDecision {
        if (manifest.versionCode <= currentVersionCode) return UpdateDecision.UpToDate
        val skipped = trigger == UpdateTrigger.AUTO && skippedVersionCode == manifest.versionCode
        return if (skipped) UpdateDecision.Skipped else UpdateDecision.Available(manifest)
    }
}
