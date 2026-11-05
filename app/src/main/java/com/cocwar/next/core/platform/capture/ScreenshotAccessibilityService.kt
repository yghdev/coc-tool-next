package com.cocwar.next.core.platform.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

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
     * 滚动截屏（PRD FR-11.2）：截一张 → 向上滑一屏 → 再截 → … → 拼接成长图。
     *
     * 内存策略：帧在内存里按 0.75 缩放保存（6 帧约 33MB），拼接后立刻回收；
     * 帧数上限 6，避免长图过高与 OOM。
     *
     * @param onProgress (已截张数, 上限)
     * @param onResult 长图文件；失败/无重叠返回 null
     */
    suspend fun captureScroll(
        maxFrames: Int = MAX_SCROLL_FRAMES,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): File? {
        val frames = ArrayList<Bitmap>(maxFrames)
        var previousSignature: List<IntArray>? = null
        for (index in 0 until maxFrames) {
            val bitmap = captureFrame() ?: break
            val scaled = scaleForStitch(bitmap)
            if (scaled !== bitmap) bitmap.recycle()
            val signature = ScrollCaptureStitcher().rowSignatures(scaled)
            if (previousSignature != null &&
                com.cocwar.next.domain.capture.OverlapFinder.findOverlapRows(previousSignature, signature) == null
            ) {
                // 没有重叠 = 滑过头或已经到底，停在这一帧之前
                scaled.recycle()
                break
            }
            frames += scaled
            previousSignature = signature
            onProgress(index + 1, maxFrames)
            if (index == maxFrames - 1) break
            if (!swipeUp()) break
            delay(SWIPE_SETTLE_MS)
        }
        if (frames.isEmpty()) return null
        val stitched = ScrollCaptureStitcher().stitch(frames)?.bitmap
        frames.forEach { it.recycle() }
        val longImage = stitched ?: return null
        val file = saveBitmap(longImage, prefix = "scroll_")
        longImage.recycle()
        return file
    }

    /** 截 1 帧并转成软件位图（硬件位图不能 getPixel）。 */
    private suspend fun captureFrame(): Bitmap? = suspendCancellableCoroutine { continuation ->
        runCatching {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val bitmap = runCatching {
                            Bitmap.wrapHardwareBuffer(screenshot.hardwareBuffer, screenshot.colorSpace)
                                ?.copy(Bitmap.Config.ARGB_8888, false)
                        }.getOrNull()
                        screenshot.hardwareBuffer.close()
                        if (continuation.isActive) continuation.resume(bitmap)
                    }

                    override fun onFailure(errorCode: Int) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                },
            )
        }.onFailure { if (continuation.isActive) continuation.resume(null) }
    }

    /** 缩放帧，控制长图内存；失败时返回原图。 */
    private fun scaleForStitch(bitmap: Bitmap): Bitmap = runCatching {
        val width = (bitmap.width * STITCH_SCALE).roundToInt()
        val height = (bitmap.height * STITCH_SCALE).roundToInt()
        Bitmap.createScaledBitmap(bitmap, width, height, true)
    }.getOrDefault(bitmap)

    /** 用无障碍手势向上滑一屏（需要配置里的 canPerformGestures）。 */
    private suspend fun swipeUp(): Boolean {
        val metrics = resources.displayMetrics
        val path = Path().apply {
            moveTo(metrics.widthPixels / 2f, metrics.heightPixels * 0.75f)
            lineTo(metrics.widthPixels / 2f, metrics.heightPixels * 0.3f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, SWIPE_DURATION_MS))
            .build()
        return suspendCancellableCoroutine { continuation ->
            val dispatched = runCatching {
                dispatchGesture(
                    gesture,
                    object : GestureResultCallback() {
                        override fun onCompleted(description: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(true)
                        }

                        override fun onCancelled(description: GestureDescription?) {
                            if (continuation.isActive) continuation.resume(false)
                        }
                    },
                    null,
                )
            }.getOrDefault(false)
            if (!dispatched && continuation.isActive) continuation.resume(false)
        }
    }

    /** 统一写盘（单张与长图共用）。 */
    private fun saveBitmap(bitmap: Bitmap, prefix: String): File? = runCatching {
        val dir = screenshotDirectory(this).apply { mkdirs() }
        val file = File(dir, "${prefix}${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { output ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
        }
        file
    }.getOrNull()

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
        val saved = saveBitmap(bitmap, prefix = "shot_") != null
        bitmap.recycle()
        saved
    }.getOrDefault(false)

    companion object {
        /** 图库/存储信息共用的截图目录（`StorageInfoRepositoryImpl` 也读这里）。 */
        fun screenshotDirectory(context: android.content.Context): File =
            File(context.filesDir, DIRECTORY_NAME)

        const val DIRECTORY_NAME = "screenshots"

        /** JPEG 质量：截图交给 OCR/看图，90 足够且体积约为 PNG 的 1/10。 */
        private const val JPEG_QUALITY = 90

        /** 滚动截屏最多截几屏（内存与长图高度的平衡）。 */
        const val MAX_SCROLL_FRAMES = 6

        /** 拼接时帧的缩放比例：0.75 在 1080p 上仍能看清名字，内存降到约一半。 */
        private const val STITCH_SCALE = 0.75f

        /** 手势滑动时长。 */
        private const val SWIPE_DURATION_MS = 320L

        /** 滑动后等待列表停稳再截下一帧。 */
        private const val SWIPE_SETTLE_MS = 650L

        /** 服务连接后由系统实例化；未开启无障碍时恒为 null。 */
        @Volatile
        var instance: ScreenshotAccessibilityService? = null
            internal set
    }
}
