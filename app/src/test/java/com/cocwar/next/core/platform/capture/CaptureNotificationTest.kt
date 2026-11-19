package com.cocwar.next.core.platform.capture

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * 截屏完成通知（PRD FR-11.7）。
 *
 * 这里锁的是「契约」而不是像素：
 * 1. 点击目标的 extra key 固定 `extra_batch_id`，值就是批次 id（导入页预选靠它）；
 * 2. 频道是独立的 DEFAULT 频道，标题=结果、正文=本批张数；
 * 3. 没有 POST_NOTIFICATIONS 时**不发通知**（改由截图工具页横幅兜底）；
 * 4. 一帧都没截到时不提醒，避免空批次把用户带到空导入页。
 */
@RunWith(AndroidJUnit4::class)
class CaptureNotificationTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val manager: NotificationManager
        get() = context.getSystemService(NotificationManager::class.java)

    @Test
    fun `点击目标带固定的批次 extra`() {
        val intent = CaptureNotification.contentIntent(context, BATCH_ID)

        assertNotNull("通知点击必须能解析到本应用的启动 Intent", intent)
        assertEquals("extra_batch_id", CaptureNotification.EXTRA_BATCH_ID)
        assertEquals(BATCH_ID, intent!!.getStringExtra(CaptureNotification.EXTRA_BATCH_ID))
        assertEquals(context.packageName, intent.component?.packageName)
    }

    @Test
    @Config(sdk = [35])
    fun `发通知时建 DEFAULT 频道并写标题正文`() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertNotNull(
            "启动 Intent 解析失败：getLaunchIntentForPackage 返回 null",
            CaptureNotification.contentIntent(context, BATCH_ID),
        )
        assertTrue(CaptureNotification.notifyBatchReady(context, BATCH_ID, frameCount = 6))

        val channel = manager.getNotificationChannel(CaptureNotification.CHANNEL_ID)
        assertNotNull("频道必须懒创建出来", channel)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, channel!!.importance)

        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(
            context.getString(R.string.capture_done_notification_title),
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
        )
        assertEquals(
            context.getString(R.string.capture_done_notification_text, 6),
            notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
        )
    }

    @Test
    @Config(sdk = [35])
    fun `没有通知权限时静默跳过`() {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertFalse("13+ 未授权时不能认为可发", CaptureNotification.canPost(context))
        assertFalse(CaptureNotification.notifyBatchReady(context, BATCH_ID, frameCount = 3))
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    @Config(sdk = [35])
    fun `没有截到图时不发通知`() {
        assertFalse(CaptureNotification.notifyBatchReady(context, BATCH_ID, frameCount = 0))
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    private companion object {
        /** 与验收命令里的值同形：批次 groupId 就是毫秒时间戳的十进制字符串。 */
        const val BATCH_ID = "1755100000000"
    }
}
