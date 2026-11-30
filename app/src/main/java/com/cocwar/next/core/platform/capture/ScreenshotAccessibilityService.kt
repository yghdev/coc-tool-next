package com.cocwar.next.core.platform.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import com.cocwar.next.domain.capture.FrameDiff
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 一次滚动截屏的产物（PRD FR-11.2 / FR-11.7）。
 *
 * [batchId] 与 [ScreenshotGrouping] 的分组键是同一个值：截屏完成通知把它带给导入页，
 * 导入页据此预选这一批，保存时再写进 `war_events.source_batch_id`（阶段3B 的 1:1 绑定）。
 */
data class CaptureBatch(
    val batchId: String,
    /** 已保存的帧文件（按截取顺序）；一帧都没截到时为空。 */
    val files: List<File>,
)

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

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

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
        // 允许系统在当前服务未禁用时重新绑定；onRebind 会恢复实例。
        return true
    }

    override fun onRebind(intent: android.content.Intent?) {
        super.onRebind(intent)
        instance = this
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        executor.shutdownNow()
        super.onDestroy()
    }

    /**
     * 滚动截屏（PRD FR-11.2）：连续截多张**独立**原图，不做拼接。
     *
     * 为什么不拼长图：截图最终要交给外部 AI 识别，模型对输入图片有尺寸上限，
     * 长条图会被强制压缩，反而把名字/星数的细节压没。分张上传（本项目已支持 7 图一次）
     * 能保留每张的原分辨率，模型自己会按提示词「合并去重」。
     *
     * 滚动步长：滑「列表高度的 [DEFAULT_SCROLL_RATIO]」，列表高度由 [ListRegionDetector] 估算，
     * 探测失败时退回屏幕高度比例。
     *
     * 停止条件：**与上一帧相比画面几乎没变化**（已到底或不可滚动），见 [FrameDiff]。
     * 这里不能用行级重叠检测做停止条件：游戏列表的滚动位移不是采样步长的整数倍，
     * 行签名无法像素级对齐，重叠会恒为 null，导致「截一张就停」（真机实测）。
     *
     * @return 批次 id（= 图库分组键）与已保存的截图文件（按截取顺序）；一帧都没截到时文件为空
     */
    suspend fun captureScroll(
        maxFrames: Int = MAX_SCROLL_FRAMES,
    ): CaptureBatch {
        val saved = ArrayList<File>(maxFrames)
        // 同一批次共用一个时间戳，图库据此把这次连续截图归为一组。
        val groupId = System.currentTimeMillis()
        var previousGrid: List<IntArray>? = null
        var region: ListRegionDetector.ListRegion? = null
        var stepPx = 0
        for (index in 0 until maxFrames) {
            val frame = captureStableFrame() ?: break
            // 首屏探测列表区域：有了它，步长与手势都在区域内，滑动距离才可控。
            if (region == null) {
                region = ListRegionDetector.detectListRegion(frame)
                stepPx = scrollStepPx(region, frame.height)
            }
            val grid = ScreenshotGrid.coarseGrid(frame)
            if (previousGrid != null &&
                FrameDiff.isSameFrame(requireNotNull(previousGrid), grid)
            ) {
                // 停在原地：已到底或该页面不可滚动，不保存重复帧。
                frame.recycle()
                break
            }
            val file = saveBitmap(frame, groupId = groupId, index = saved.size + 1)
            frame.recycle()
            if (file != null) saved += file
            previousGrid = grid
            if (index == maxFrames - 1) break
            if (!swipeUp(segmentHeightPx = stepPx, region = region)) break
            delay(SWIPE_SETTLE_MS)
        }
        return CaptureBatch(batchId = groupId.toString(), files = saved)
    }

    /**
     * 本次滑动距离。
     *
     * 有列表区时 = 列表高度 × (1 − 目标重叠)，否则退回整屏比例；两者都限幅，
     * 防止手势过短被当成点击、过长靠惯性甩过头。
     */
    private fun scrollStepPx(region: ListRegionDetector.ListRegion?, frameHeight: Int): Int {
        val base = region?.heightPx ?: frameHeight
        val planned = ScrollWindowPlanner.scrollDistancePx(base)
        val min = (base * MIN_STEP_RATIO).roundToInt()
        val max = (base * MAX_STEP_RATIO).roundToInt()
        return planned.coerceIn(min, max)
    }

    /**
     * 截一帧，并在拿到「全黑/空白帧」时重试。
     *
     * 隐藏悬浮窗后系统可能还没合成完整画面（真机偶发全黑帧），
     * 直接保存会得到一张 6 KB 的纯黑图；重试比让用户重来便宜。
     */
    private suspend fun captureStableFrame(): Bitmap? {
        repeat(BLANK_FRAME_RETRIES + 1) { attempt ->
            val frame = captureFrame() ?: return null
            if (!isBlank(frame)) return frame
            Log.w(TAG, "blank frame, retry attempt=$attempt")
            frame.recycle()
            delay(BLANK_FRAME_RETRY_DELAY_MS)
        }
        return null
    }

    /** 整帧几乎纯色（未合成完成）时返回 true。 */
    private fun isBlank(bitmap: Bitmap): Boolean {
        val grid = ScreenshotGrid.coarseGrid(bitmap)
        var min = Int.MAX_VALUE
        var max = Int.MIN_VALUE
        for (row in grid) {
            for (value in row) {
                if (value < min) min = value
                if (value > max) max = value
            }
        }
        return min == Int.MAX_VALUE || max - min < BLANK_FRAME_SPREAD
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
                        Log.w(TAG, "takeScreenshot failed code=$errorCode")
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

    /**
     * 用无障碍手势向上滑一屏（需要配置里的 canPerformGestures）。
     *
     * 两个关键约束（真机实测 "滑过头丢行" 就是因为没守）：
     * 1. 起点/终点必须落在**列表区域内**：滑到区域外会被当成拖地图或点空白，
     *    滚动距离与手指位移脱钩；
     * 2. 手势要**慢**（[SWIPE_DURATION_MS]）：游戏的滚动带惯性，快速抬手会额外甩出
     *    一大段，实际位移远超规划步长。
     *
     * @param segmentHeightPx 本次要滑过的列表区高度（已乘重叠比例的步长）
     * @param region 列表区；null 时退回整屏比例
     */
    private suspend fun swipeUp(
        segmentHeightPx: Int,
        region: ListRegionDetector.ListRegion?,
    ): Boolean {
        val metrics = resources.displayMetrics
        val screenHeight = metrics.heightPixels.toFloat()
        val top = region?.topPx?.toFloat() ?: (screenHeight * DEFAULT_REGION_TOP_RATIO)
        val bottom = region?.bottomPx?.toFloat() ?: (screenHeight * DEFAULT_REGION_BOTTOM_RATIO)
        val distance = segmentHeightPx.toFloat().coerceAtMost(bottom - top)
        // 从区域下部起手、在区域内收手：两端都留一点边距，避开列表头/底部按钮。
        val margin = (bottom - top) * SWIPE_EDGE_MARGIN_RATIO
        val startY = bottom - margin
        val endY = (startY - distance).coerceAtLeast(top + margin)
        val path = Path().apply {
            moveTo(metrics.widthPixels / 2f, startY)
            lineTo(metrics.widthPixels / 2f, endY)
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
    private fun saveBitmap(bitmap: Bitmap, groupId: Long, index: Int): File? = runCatching {
        val dir = screenshotDirectory(this).apply { mkdirs() }
        val file = File(dir, ScreenshotGrouping.fileName(groupId, index))
        FileOutputStream(file).use { output ->
            // **无损 PNG**：截图最终要交给外部 AI / OCR，JPEG 的有损压缩会让模型把整行切丢
            // （实测同一张图 JPEG q92 上传 10 次有 7–8 次丢行，PNG 为 0）。代价是体积约 2.5 倍，
            // 截图目录本身有清理入口，值得。
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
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
        val saved = saveBitmap(bitmap, groupId = System.currentTimeMillis(), index = 1) != null
        bitmap.recycle()
        saved
    }.getOrDefault(false)

    companion object {
        /** 图库/存储信息共用的截图目录（`StorageInfoRepositoryImpl` 也读这里）。 */
        fun screenshotDirectory(context: android.content.Context): File =
            File(context.filesDir, DIRECTORY_NAME)

        const val DIRECTORY_NAME = "screenshots"

        /** 滚动截屏最多截几屏（一批最多 12 张，超过时由用户分批分享）。 */
        const val MAX_SCROLL_FRAMES = 12

        /** 步长上下限（占列表区/屏幕高度的比例）。 */
        private const val MIN_STEP_RATIO = 0.35f
        private const val MAX_STEP_RATIO = 0.75f

        /** 未探测到列表区时的默认区域（屏幕高度比例）。 */
        private const val DEFAULT_REGION_TOP_RATIO = 0.15f
        private const val DEFAULT_REGION_BOTTOM_RATIO = 0.85f

        /** 手势两端在列表区内的留白比例（避开列表头与底部按钮）。 */
        private const val SWIPE_EDGE_MARGIN_RATIO = 0.06f

        /** 全黑/空白帧重试次数与间隔（隐藏浮层后系统可能未合成完整）。 */
        private const val BLANK_FRAME_RETRIES = 2
        private const val BLANK_FRAME_RETRY_DELAY_MS = 180L

        /** 粗网格灰度极差小于该值视为空白帧。 */
        private const val BLANK_FRAME_SPREAD = 6

        /** 拼接时帧的缩放比例：0.75 在 1080p 上仍能看清名字，内存降到约一半。 */
        private const val STITCH_SCALE = 0.75f

        /** 手势滑动时长：故意放慢，避免游戏的惯性甩动让实际位移超出步长（会丢行）。 */
        private const val SWIPE_DURATION_MS = 700L

        /** 滑动后等待列表停稳再截下一帧（含惯性回弹）。 */
        private const val SWIPE_SETTLE_MS = 900L

        /** 服务连接后由系统实例化；未开启无障碍时恒为 null。 */
        @Volatile
        var instance: ScreenshotAccessibilityService? = null
            internal set

        private const val TAG = "CocCapture"
    }
}