package com.cocwar.next.core.platform.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.cocwar.next.R

/** 悬浮球常驻通知的懒创建逻辑。 */
internal object FloatingBallNotifications {
    private const val CHANNEL_ID = "floating_ball"

    fun build(context: Context): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.floating_ball_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = context.getString(R.string.floating_ball_channel_description) },
            )
        }
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(context.getString(R.string.floating_ball_notification_title))
            .setContentText(context.getString(R.string.floating_ball_notification_text))
            .setOngoing(true)
            .build()
    }
}
