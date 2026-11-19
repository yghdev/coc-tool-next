package com.cocwar.next.core.platform.capture

import android.content.Context
import android.provider.Settings
import com.cocwar.next.core.platform.GameLauncher
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.domain.capture.CaptureReadiness

/**
 * 「去截屏」的权限体检探针（PRD FR-11.6）。
 *
 * 只探测系统事实、不做任何判断、不弹窗：缺哪项、下一步去哪由
 * [com.cocwar.next.domain.capture.decideCaptureLaunch] 决定。
 *
 * 入口（战报页顶栏）与「截图工具」页共用本探针，避免两处各写一套
 * 「算不算开着」，出现「入口说齐备、工具页说没开」的矛盾。
 */
object CaptureReadinessProbe {

    /**
     * 读一次完整体检结果。
     *
     * @param notificationRequested 是否已经问过一次通知权限（来自 DataStore 的 UI 偏好）
     */
    fun read(
        context: Context,
        gameLauncher: GameLauncher,
        notificationRequested: Boolean,
    ): CaptureReadiness = CaptureReadiness(
        overlayGranted = FloatingBallController.canDrawOverlays(context),
        accessibilityEnabled = isAccessibilityServiceEnabled(context),
        accessibilityConnected = ScreenshotAccessibilityService.instance != null,
        notificationsGranted = CaptureNotification.canPost(context),
        notificationRequested = notificationRequested,
        gameInstalled = gameLauncher.isInstalled(),
    )

    /**
     * 系统无障碍里是否勾选了本应用的截屏服务。
     *
     * 只读 [Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES]（应用没有权限反向查询运行态），
     * 「服务真的连上了」由 [ScreenshotAccessibilityService.instance] 单独判断。
     */
    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabled = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ).orEmpty()
        val target = "${context.packageName}/${ScreenshotAccessibilityService::class.java.name}"
        return enabled.split(':').any { it.equals(target, ignoreCase = true) }
    }
}
