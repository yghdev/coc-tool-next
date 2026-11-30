package com.cocwar.next.core.platform.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.cocwar.next.R

/**
 * 截屏完成通知（PRD FR-11.7）。
 *
 * 标题 = 结果、正文 = 动作；点击直达导入页并预选该批次，批次 id 的 extra key
 * **固定为 [EXTRA_BATCH_ID]**（通知、adb 验收命令、导入页预选三处共用同一个键）。
 *
 * 频道单独一个（DEFAULT 重要性），不与悬浮球的前台服务频道混用：关掉「悬浮球常驻」
 * 不该顺带关掉「截好了」的提醒，反之亦然。频道懒创建——用户从不截屏就不会有频道。
 */
object CaptureNotification {

    /** 频道 id（DEFAULT）：与悬浮球前台服务频道分开。 */
    const val CHANNEL_ID = "capture_done"

    /** 通知 id：与悬浮球常驻通知（1001）错开；同一批次重复提醒是覆盖而不是叠加。 */
    const val NOTIFICATION_ID = 1002

    /** 批次 id 的 extra key。**不得改名**：通知点击、验收命令、导入页预选都读它。 */
    const val EXTRA_BATCH_ID = "extra_batch_id"

    /** 批次类型（WAR / ROSTER / UNKNOWN）；旧通知没有该 extra，读取时按 UNKNOWN 处理。 */
    const val EXTRA_BATCH_KIND = "extra_batch_kind"

    /**
     * 当前能不能发通知。
     *
     * Android 13+ 需要 POST_NOTIFICATIONS 运行时权限，13 以下默认开启。
     * 没有权限时调用方走「截图工具页横幅」兜底，不弹一条用户永远看不到的通知。
     */
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /**
     * 通知点击目标：带 [EXTRA_BATCH_ID] 的启动 Intent。
     *
     * 用系统的启动 Intent 而不是写死 Activity 类：`core/platform` 不应该反向依赖 `app/`。
     * 附加 SINGLE_TOP + CLEAR_TOP 让 App 已在后台时回到既有实例（走 onNewIntent），
     * 而不是再叠一个新的任务栈。
     *
     * @return 系统拿不到启动 Intent（理论上不会发生）时为 null，调用方据此跳过通知
     */
    fun contentIntent(context: Context, batchId: String, kind: String = "UNKNOWN"): Intent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            putExtra(EXTRA_BATCH_ID, batchId)
            putExtra(EXTRA_BATCH_KIND, kind)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

    /**
     * 一批截图存完后提醒用户（FR-11.7）：标题 = 结果，正文 = 本批张数与动作。
     *
     * @return true = 已发出；false = 没有通知权限 / 拿不到启动 Intent / 系统拒绝
     */
    fun notifyBatchReady(context: Context, batchId: String, frameCount: Int, kind: String = "UNKNOWN"): Boolean {
        if (batchId.isBlank() || frameCount <= 0) return false
        if (!canPost(context)) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val pendingIntent = contentIntent(context, batchId, kind)?.let { intent ->
            PendingIntent.getActivity(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } ?: return false
        ensureChannel(context, manager)
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_topbar_capture)
            .setContentTitle(context.getString(R.string.capture_done_notification_title))
            .setContentText(context.getString(R.string.capture_done_notification_text, frameCount))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        return runCatching {
            manager.notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    /** 懒创建频道：只有真要发通知时才建，系统设置里不会出现一个空频道。 */
    private fun ensureChannel(context: Context, manager: NotificationManager) {
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.capture_done_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.capture_done_channel_description)
            },
        )
    }

    private const val REQUEST_CODE = 2001
}