package com.cocwar.next.core.platform.overlay

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * 悬浮球开关（PRD FR-10.3 截图工具设置 / FR-11.1）。
 *
 * 只负责「能不能开 / 开 / 关 / 去授权」这四件事，界面拿它做开关与引导；
 * 具体的悬浮窗与通知在 [FloatingBallService]。
 */
object FloatingBallController {

    /** 悬浮窗权限是否已授予（未授予时连请求都不会弹，必须走系统设置页）。 */
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** 去系统的「显示在其他应用上层」授权页。 */
    fun overlayPermissionIntent(context: Context): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 去系统的无障碍设置页，让用户手动开启截屏服务（应用无法自行开启）。 */
    fun accessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 启动悬浮球；没有悬浮窗权限时返回 false，由界面先去授权。 */
    fun start(context: Context): Boolean {
        if (!canDrawOverlays(context)) return false
        return runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, FloatingBallService::class.java),
            )
            true
        }.getOrDefault(false)
    }

    fun stop(context: Context) {
        runCatching { context.stopService(Intent(context, FloatingBallService::class.java)) }
    }

    /**
     * 悬浮球服务是否在运行。
     *
     * 界面开关必须读真实状态：只靠本地 remember 会在重进页面时显示成「关」，
     * 但悬浮球其实还在屏幕上。API 26+ 的 getRunningServices 只返回本应用的服务，
     * 不需要额外权限。
     */
    @Suppress("DEPRECATION")
    fun isRunning(context: Context): Boolean {
        val manager = context.getSystemService(android.app.ActivityManager::class.java) ?: return false
        return runCatching {
            manager.getRunningServices(Int.MAX_VALUE).any { info ->
                info.service.className == FloatingBallService::class.java.name
            }
        }.getOrDefault(false)
    }
}
