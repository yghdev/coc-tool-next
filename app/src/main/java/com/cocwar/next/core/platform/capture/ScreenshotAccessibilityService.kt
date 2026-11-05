package com.cocwar.next.core.platform.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * 无障碍截屏服务（PRD FR-11.2 的 Spike 实现）。
 *
 * 只做「拿到一张当前屏幕」这一件事：`AccessibilityService.takeScreenshot`（API 30+），
 * 成功则把 PNG 落到 `filesDir/screenshots/`，失败返回 false 由调用方提示。
 *
 * 多屏拼接（滚动截屏）不在本 Spike 里做——先确认单独一次截屏可用，再决定是否值得继续。
 */
class ScreenshotAccessibilityService : AccessibilityService() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 100
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        executor.shutdownNow()
        super.onDestroy()
    }

    /**
     * 截取当前屏幕并保存。
     *
     * @param onResult true = 已保存到 [screenshotDirectory]；false = 权限/系统拒绝或写盘失败。
     */
    fun capture(onResult: (Boolean) -> Unit) {
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val saved = saveToDisk(screenshot.hardwareBuffer, screenshot.colorSpace)
                        screenshot.hardwareBuffer.close()
                        mainHandler.post { onResult(saved) }
                    }

                    override fun onFailure(errorCode: Int) {
                        mainHandler.post { onResult(false) }
                    }
                },
            )
        }.onFailure { mainHandler.post { onResult(false) } }
    }

    private fun saveToDisk(
        buffer: android.hardware.HardwareBuffer,
        colorSpace: android.graphics.ColorSpace,
    ): Boolean = runCatching {
        val bitmap = Bitmap.wrapHardwareBuffer(buffer, colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
            ?: return false
        val dir = screenshotDirectory(this).apply { mkdirs() }
        // 用 JPEG 而不是 PNG：PNG 无损，纯色界面 290KB、色彩丰富的游戏画面能到 5MB+，
        // 体积差 20 倍且无收益（OCR 与看图都不需要无损）。
        val file = File(dir, "shot_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        }
        bitmap.recycle()
        true
    }.getOrDefault(false)

    companion object {
        /** 图库/存储信息共用的截图目录（`StorageInfoRepositoryImpl` 也读这里）。 */
        fun screenshotDirectory(context: android.content.Context): File =
            File(context.filesDir, DIRECTORY_NAME)

        const val DIRECTORY_NAME = "screenshots"

        /** JPEG 质量：截图交给 OCR/看图，90 足够且体积约为 PNG 的 1/10。 */
        private const val JPEG_QUALITY = 90

        /** 服务连接后由系统实例化；未开启无障碍时恒为 null。 */
        @Volatile
        var instance: ScreenshotAccessibilityService? = null
            internal set
    }
}
