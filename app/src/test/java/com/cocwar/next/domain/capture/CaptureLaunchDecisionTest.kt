package com.cocwar.next.domain.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 「去截屏」决策矩阵（PRD FR-11.6）。
 *
 * 每一个缺失项与组合都在这里锁死：界面不再写 if 链，行为差异只可能来自本函数，
 * 所以回归风险全部收进这一组纯 JVM 用例。
 */
class CaptureLaunchDecisionTest {

    /** 全齐备：直接启动悬浮球 + 游戏，不进工具页。 */
    @Test
    fun `全齐备时直接启动截屏`() {
        val decision = decideCaptureLaunch(ready())

        assertEquals(CaptureNextAction.START_CAPTURE, decision.action)
        assertEquals(CaptureHint.READY, decision.hint)
        assertNull(decision.highlight)
        assertFalse(decision.opensTools)
        assertTrue(decision.missing.isEmpty())
    }

    @Test
    fun `缺悬浮窗时先去授权并高亮悬浮球`() {
        val decision = decideCaptureLaunch(ready().copy(overlayGranted = false))

        assertEquals(CaptureNextAction.REQUEST_OVERLAY, decision.action)
        assertEquals(CaptureHint.OVERLAY_MISSING, decision.hint)
        assertEquals(ScreenshotToolItem.OVERLAY_BALL, decision.highlight)
        assertEquals(listOf(CaptureMissing.OVERLAY), decision.missing)
        assertTrue(decision.opensTools)
    }

    @Test
    fun `无障碍没启用时去系统设置并高亮无障碍截屏`() {
        val decision = decideCaptureLaunch(
            ready().copy(accessibilityEnabled = false, accessibilityConnected = false),
        )

        assertEquals(CaptureNextAction.OPEN_ACCESSIBILITY, decision.action)
        assertEquals(CaptureHint.ACCESSIBILITY_DISABLED, decision.hint)
        assertEquals(ScreenshotToolItem.ACCESSIBILITY_CAPTURE, decision.highlight)
        assertEquals(listOf(CaptureMissing.ACCESSIBILITY), decision.missing)
    }

    @Test
    fun `无障碍已启用但服务没连上时也是去无障碍设置但文案不同`() {
        val decision = decideCaptureLaunch(ready().copy(accessibilityConnected = false))

        assertEquals(CaptureNextAction.OPEN_ACCESSIBILITY, decision.action)
        assertEquals(CaptureHint.ACCESSIBILITY_NOT_CONNECTED, decision.hint)
        assertEquals(ScreenshotToolItem.ACCESSIBILITY_CAPTURE, decision.highlight)
        assertEquals(listOf(CaptureMissing.ACCESSIBILITY_CONNECTION), decision.missing)
    }

    @Test
    fun `游戏没装时提示先装并且不申请通知权限`() {
        val decision = decideCaptureLaunch(
            ready().copy(gameInstalled = false, notificationsGranted = false),
        )

        assertEquals(CaptureNextAction.INSTALL_GAME, decision.action)
        assertEquals(CaptureHint.GAME_MISSING, decision.hint)
        assertEquals(ScreenshotToolItem.GAME_INSTALL, decision.highlight)
        // 游戏排在通知之前：没装游戏时不该先弹一次通知权限。
        assertTrue(decision.missing.contains(CaptureMissing.GAME))
        assertTrue(decision.missing.contains(CaptureMissing.NOTIFICATIONS))
    }

    @Test
    fun `首次缺通知权限时申请一次`() {
        val decision = decideCaptureLaunch(
            ready().copy(notificationsGranted = false, notificationRequested = false),
        )

        assertEquals(CaptureNextAction.REQUEST_NOTIFICATION, decision.action)
        assertEquals(CaptureHint.NOTIFICATION_MISSING, decision.hint)
        assertEquals(ScreenshotToolItem.NOTIFICATION, decision.highlight)
    }

    @Test
    fun `问过且仍被拒时不再拦人直接启动截屏`() {
        val decision = decideCaptureLaunch(
            ready().copy(notificationsGranted = false, notificationRequested = true),
        )

        assertEquals(CaptureNextAction.START_CAPTURE, decision.action)
        assertNull(decision.highlight)
        // 缺失项仍然如实记录，只是不再阻塞。
        assertEquals(listOf(CaptureMissing.NOTIFICATIONS), decision.missing)
    }

    @Test
    fun `多项缺失时悬浮窗优先且缺失项全部列出`() {
        val decision = decideCaptureLaunch(
            CaptureReadiness(
                overlayGranted = false,
                accessibilityEnabled = false,
                accessibilityConnected = false,
                notificationsGranted = false,
                notificationRequested = false,
                gameInstalled = false,
            ),
        )

        assertEquals(CaptureNextAction.REQUEST_OVERLAY, decision.action)
        assertEquals(
            listOf(
                CaptureMissing.OVERLAY,
                CaptureMissing.ACCESSIBILITY,
                CaptureMissing.GAME,
                CaptureMissing.NOTIFICATIONS,
            ),
            decision.missing,
        )
    }

    @Test
    fun `无障碍优先于游戏与通知`() {
        val decision = decideCaptureLaunch(
            ready().copy(
                accessibilityEnabled = false,
                accessibilityConnected = false,
                gameInstalled = false,
                notificationsGranted = false,
            ),
        )

        assertEquals(CaptureNextAction.OPEN_ACCESSIBILITY, decision.action)
        assertEquals(ScreenshotToolItem.ACCESSIBILITY_CAPTURE, decision.highlight)
    }

    @Test
    fun `低版本 Android 没有通知权限概念时视为已授予`() {
        // API 33 以下探针恒给 true，因此这里只剩「全齐备」一条路。
        val decision = decideCaptureLaunch(
            ready().copy(notificationsGranted = true, notificationRequested = false),
        )

        assertEquals(CaptureNextAction.START_CAPTURE, decision.action)
        assertTrue(decision.missing.isEmpty())
    }

    /** 全齐备基线：每类缺失都由单个字段翻转得到，矩阵可读。 */
    private fun ready() = CaptureReadiness(
        overlayGranted = true,
        accessibilityEnabled = true,
        accessibilityConnected = true,
        notificationsGranted = true,
        notificationRequested = false,
        gameInstalled = true,
    )
}
