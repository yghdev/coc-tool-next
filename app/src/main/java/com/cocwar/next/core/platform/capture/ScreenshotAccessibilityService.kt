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
     * 滚动截屏（PRD FR-11.2）：连续截多张**独立**原图，不做拼接。
     *
     * 为什么不拼长图：截图最终要交给云端多模态模型识别，模型对输入图片有尺寸上限，
     * 长条图会被强制压缩，反而把名字/星数的细节压没。分张上传（本项目已支持 7 图一次）
     * 能保留每张的原分辨率，模型自己会按提示词「合并去重」。
     *
     * 滚动步长：滑「列表高度的 [SCROLL_RATIO]」，保证相邻两张有 20%~30% 重叠，
     * 这样即使步长有误差也不会漏行；重叠量由 [ScrollWindowDetector] 估算的列表高度决定。
     *
     * @param onProgress (已截张数, 上限)
     * @return 已保存的截图文件（按截取顺序）；一帧都没截到时为空
     */
    suspend fun captureScroll(
        maxFrames: Int = MAX_SCROLL_FRAMES,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): List<File> {
        val saved = ArrayList<File>(maxFrames)
        var previousSignature: List<IntArray>? = null
        var listHeightPx: Int? = null
        var scrollRatio = DEFAULT_SWIPE_RATIO
        for (index in 0 until maxFrames) {
            val frame = captureFrame() ?: break
            // 首屏探测列表区域高度：有了它，后面每屏按「列表高度 × 比例」滑，
            // 比按整屏比例滑稳定得多（列表通常只占屏幕一部分）。
            if (listHeightPx == null) {
                listHeightPx = ListRegionDetector.detectListHeightPx(frame)
                listHeightPx?.let { height ->
                    scrollRatio = (
                        ScrollWindowPlanner.scrollDistancePx(height).toFloat() / frame.height
                        ).coerceIn(0.2f, 0.9f)
                }
            }
            val signature = ScrollCaptureStitcher().rowSignatures(frame)
            if (previousSignature != null) {
                val overlapRows = com.cocwar.next.domain.capture.OverlapFinder
                    .findOverlapRows(previousSignature, signature, minOverlapRows = 1)
                if (overlapRows == null) {
                    // 画面没动（已到底/不可滚动）或跳得太多：停在这里，不保存重复帧
                    frame.recycle()
                    break
                }
                // 闭环校正：用实测重叠反推下一次该滑多少
                val reference = listHeightPx ?: frame.height
                val overlapRatio = (
                    overlapRows.toFloat() * ScrollCaptureStitcher.ROW_STRIDE_PX / reference
                    ).coerceIn(0f, 1f)
                scrollRatio = ScrollWindowPlanner.correct(scrollRatio, overlapRatio)
            }
            val file = saveBitmap(frame, prefix = "shot_")
            frame.recycle()
            if (file != null) saved += file
            previousSignature = signature
            onProgress(saved.size, maxFrames)
            if (index == maxFrames - 1) break
            if (!swipeUp(ratio = scrollRatio)) break
            delay(SWIPE_SETTLE_MS)
        }
        return saved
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
    private suspend fun swipeUp(ratio: Float = DEFAULT_SWIPE_RATIO): Boolean {
        val metrics = resources.displayMetrics
        val distance = metrics.heightPixels * ratio.coerceIn(0.2f, 0.9f)
        val startY = metrics.heightPixels * 0.75f
        val path = Path().apply {
            moveTo(metrics.widthPixels / 2f, startY)
            lineTo(metrics.widthPixels / 2f, (startY - distance).coerceAtLeast(0f))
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

        /** 滚动截屏最多截几屏（每张独立上传，6 张已覆盖 50 人名单）。 */
        const val MAX_SCROLL_FRAMES = 6

        /** 每屏滑动占屏幕高度的比例（滑动距离的兜底值）。 */
        private const val DEFAULT_SWIPE_RATIO = 0.55f

        /** 有列表高度估计时，每屏滑动 ≈ 列表高度 × 该比例，留出重叠避免漏行。 */
        private const val DEFAULT_SCROLL_RATIO = 0.55f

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
