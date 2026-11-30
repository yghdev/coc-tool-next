package com.cocwar.next.core.platform.overlay

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.cocwar.next.R
import com.cocwar.next.core.platform.AndroidGameLauncher
import com.cocwar.next.core.platform.capture.CaptureBatch
import com.cocwar.next.core.platform.capture.CaptureNotification
import com.cocwar.next.core.platform.capture.ScreenshotClassifier
import com.cocwar.next.core.platform.capture.ScreenshotClassification
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.ScreenshotBatchInfo
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 悬浮球（PRD FR-11.1 的 Spike 实现）。
 *
 * 形态：前台服务 + `TYPE_APPLICATION_OVERLAY` 悬浮窗，可拖动、松手贴边；
 * 单击 = 启动游戏（FR-11.3），长按 = 调无障碍截屏（FR-11.2）。
 *
 * Spike 关注点是「能不能常驻 / 能不能覆盖在游戏上层 / 返回 App 是否崩」，
 * 因此 UI 只做最小可辨认（品牌绿圆形 + 「战」字），不引入复杂绘制与动效。
 */
class FloatingBallService : Service() {

    private lateinit var windowManager: WindowManager
    private var ball: View? = null
    private lateinit var params: WindowManager.LayoutParams

    private var downX = 0f
    private var downY = 0f
    private var downRawX = 0f
    private var downRawY = 0f
    private var downAt = 0L
    private var dragging = false
    private var longPressSent = false
    private var hudView: View? = null
    private var menuView: View? = null
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main,
    )
    private var scrollJob: kotlinx.coroutines.Job? = null

    /** 上一次已提醒过的批次 id：同一批截图只提醒一次（FR-11.7）。 */
    private var lastNotifiedBatchId: String? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, FloatingBallNotifications.build(this))
        windowManager = getSystemService(WindowManager::class.java)
        addBall()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        ball?.let { view -> runCatching { windowManager.removeView(view) } }
        ball = null
        hudView?.let { runCatching { windowManager.removeView(it) } }
        hudView = null
        menuView?.let { runCatching { windowManager.removeView(it) } }
        menuView = null
        mainHandler.removeCallbacksAndMessages(HUD_TOKEN)
        scrollJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun addBall() {
        if (!Settings.canDrawOverlays(this)) return
        if (ball != null) return
        val size = (BALL_SIZE_DP * resources.displayMetrics.density).roundToInt()
        val view = FrameLayout(this).apply {
            addView(FloatingBallView(this@FloatingBallService, size), FrameLayout.LayoutParams(size, size))
        }
        params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // 不抢焦点：悬浮球不能拦截游戏的输入，也不能弹输入法。
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size - MARGIN_DP
            y = resources.displayMetrics.heightPixels / 3
        }
        view.setOnTouchListener(::onBallTouch)
        runCatching {
            windowManager.addView(view, params)
            ball = view
        }
    }

    private fun onBallTouch(view: View, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = params.x.toFloat()
                downY = params.y.toFloat()
                downRawX = event.rawX
                downRawY = event.rawY
                downAt = System.currentTimeMillis()
                dragging = false
                longPressSent = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (abs(dx) > TOUCH_SLOP_PX || abs(dy) > TOUCH_SLOP_PX) dragging = true
                if (dragging) {
                    params.x = (downX + dx).roundToInt().coerceAtLeast(0)
                    params.y = (downY + dy).roundToInt().coerceAtLeast(0)
                    runCatching { windowManager.updateViewLayout(view, params) }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    snapToEdge(view)
                } else if (System.currentTimeMillis() - downAt >= LONG_PRESS_MS) {
                    longPressSent = true
                    openCaptureMenu()
                } else {
                    startGame()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> return true
        }
        return false
    }

    /** 松手贴边：只保留左右两侧，避免悬浮球停在屏幕中间挡住数据。 */
    private fun snapToEdge(view: View) {
        val screenWidth = resources.displayMetrics.widthPixels
        val size = params.width
        params.x = if (params.x + size / 2 < screenWidth / 2) MARGIN_DP else screenWidth - size - MARGIN_DP
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun startGame() {
        AndroidGameLauncher(applicationContext).launch()
    }

    /**
     * 长按悬浮球 = 滚动截屏（PRD FR-11.2）。
     *
     * 会在当前屏幕上连续截多帧并**分张保存**（不拼长图）；不能滚动的页面只会得到 1 帧，
     * 行为上等价于单张截图，不需要额外的「单张/滚动」开关。存完发一次完成通知（FR-11.7）。
     */
    private fun captureScroll(forcedKind: ScreenshotKind? = null) {
        val service = ScreenshotAccessibilityService.instance
        if (service == null) {
            showHud(getString(R.string.capture_service_disabled))
            return
        }
        if (scrollJob?.isActive == true) return
        // takeScreenshot 会把悬浮球/HUD 一起截进去，先整体隐藏，截完再恢复。
        clearHud()
        setOverlayVisible(false)
        scrollJob = scope.launch {
            // 等一帧让 WindowManager 把浮层从合成结果里移除，否则首帧仍会带上悬浮球。
            delay(OVERLAY_HIDE_SETTLE_MS)
            val batch = runCatching { service.captureScroll() }.getOrNull()
            setOverlayVisible(true)
            if (batch == null || batch.files.isEmpty()) {
                showHud(getString(R.string.capture_result_failed))
                return@launch
            }
            val classification = withContext(Dispatchers.IO) { classifyBatch(batch, forcedKind) }
            val repository = EntryPointAccessors.fromApplication(applicationContext, com.cocwar.next.core.platform.PlatformEntryPoint::class.java).screenshotIndexRepository()
            runCatching {
                withContext(Dispatchers.IO) {
                    repository.upsert(
                        ScreenshotBatchInfo(
                            batchId = batch.batchId,
                            kind = classification.kind,
                            source = if (forcedKind == null) "AUTO" else "USER",
                            confidence = classification.confidence,
                            capturedAt = System.currentTimeMillis(),
                            rosterUpdatedAt = null,
                        ),
                    )
                }
            }
            showHud(getString(R.string.capture_scroll_done, batch.files.size))
            notifyCaptureDone(batch, classification.kind.name)
        }
    }

    /**
     * 截屏完成通知（PRD FR-11.7）：标题 = 结果、正文 = 动作，点击直达导入页并预选该批次。
     *
     * 没有通知权限时静默跳过——用户在游戏里看不到横幅，回到 App 后由「截图工具」页的
     * 兜底横幅接手。同一批次只提醒一次。
     */
    private fun notifyCaptureDone(batch: CaptureBatch, kind: String = "UNKNOWN") {
        if (batch.batchId == lastNotifiedBatchId) return
        if (CaptureNotification.notifyBatchReady(this, batch.batchId, batch.files.size, kind)) {
            lastNotifiedBatchId = batch.batchId
        }
    }

    /** 隐藏/恢复悬浮球与 HUD（截图期间不能出现在画面里）。 */
    private fun setOverlayVisible(visible: Boolean) {
        val visibility = if (visible) View.VISIBLE else View.GONE
        ball?.visibility = visibility
        hudView?.visibility = visibility
    }

    /** 移除当前 HUD；注意不要碰 scrollJob/scope，否则会取消正在执行的滚动截屏。 */
    private fun clearHud() {
        mainHandler.removeCallbacksAndMessages(HUD_TOKEN)
        hudView?.let { runCatching { windowManager.removeView(it) } }
        hudView = null
    }

    /**
     * 在当前屏幕顶部短暂显示一行提示。
     *
     * 不用 Toast：应用在后台时（用户在游戏里）Toast 在 Android 12+ / 部分 ROM 会被抑制，
     * 用户看不到「已截屏」。我们本来就有悬浮窗权限，用自己的 overlay 保证一定能看到。
     */
    private fun showHud(message: String) {
        if (!Settings.canDrawOverlays(this)) return
        // 只清理上一条 HUD；不能碰 scrollJob/scope，否则会取消正在执行的滚动截屏。
        clearHud()

        val density = resources.displayMetrics.density
        val view = TextView(this).apply {
            text = message
            setTextColor(Color.WHITE)
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(
                (HUD_PADDING_DP * density).roundToInt(),
                (HUD_PADDING_DP * density).roundToInt() / 2,
                (HUD_PADDING_DP * density).roundToInt(),
                (HUD_PADDING_DP * density).roundToInt() / 2,
            )
            background = GradientDrawable().apply {
                cornerRadius = HUD_RADIUS_DP * density
                setColor(0xE6202722.toInt())
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (HUD_TOP_DP * density).roundToInt()
        }
        runCatching {
            windowManager.addView(view, params)
            hudView = view
            mainHandler.postAtTime(
                { hudView?.let { runCatching { windowManager.removeView(it) } }; hudView = null },
                HUD_TOKEN,
                android.os.SystemClock.uptimeMillis() + HUD_DURATION_MS,
            )
        }
    }

    private fun classifyBatch(batch: CaptureBatch, forcedKind: ScreenshotKind?): ScreenshotClassification {
        if (forcedKind != null) {
            return ScreenshotClassification(forcedKind, com.cocwar.next.domain.capture.ScreenshotKindDecision.decide(0, 0), 1f)
        }
        val bitmaps = batch.files.take(3).mapNotNull { file ->
            runCatching { android.graphics.BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
        }
        if (bitmaps.isEmpty()) return ScreenshotClassification(
            ScreenshotKind.UNKNOWN,
            com.cocwar.next.domain.capture.ScreenshotKindDecision.decide(0, 0),
            0f,
        )
        return runCatching { ScreenshotClassifier.classifyBatch(bitmaps) }.getOrElse {
            ScreenshotClassification(ScreenshotKind.UNKNOWN, com.cocwar.next.domain.capture.ScreenshotKindDecision.decide(0, 0), 0f)
        }.also { bitmaps.forEach { bitmap -> bitmap.recycle() } }
    }

    private fun openCaptureMenu() {
        if (!Settings.canDrawOverlays(this)) return
        dismissMenu()
        val density = resources.displayMetrics.density
        val menuWidth = (MENU_WIDTH_DP * density).roundToInt()
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((MENU_PADDING_DP * density).roundToInt(), (MENU_PADDING_DP * density).roundToInt(), (MENU_PADDING_DP * density).roundToInt(), (MENU_PADDING_DP * density).roundToInt())
            background = GradientDrawable().apply {
                cornerRadius = MENU_RADIUS_DP * density
                setColor(0xF21F2A25.toInt())
                setStroke(density.roundToInt(), 0x33FFFFFF)
            }
        }
        container.addView(TextView(this).apply {
            text = getString(R.string.floating_menu_title)
            setTextColor(0xCCFFFFFF.toInt())
            textSize = 12f
            setPadding(0, 0, 0, (6 * density).roundToInt())
        })
        fun addAction(label: String, kind: ScreenshotKind) {
            container.addView(TextView(this).apply {
                text = label
                setTextColor(Color.WHITE)
                textSize = 15f
                setPadding((8 * density).roundToInt(), (10 * density).roundToInt(), (8 * density).roundToInt(), (10 * density).roundToInt())
                isClickable = true
                setOnClickListener {
                    dismissMenu()
                    captureScroll(kind)
                }
            })
        }
        addAction(getString(R.string.floating_menu_war), ScreenshotKind.WAR)
        addAction(getString(R.string.floating_menu_roster), ScreenshotKind.ROSTER)
        val menuParams = WindowManager.LayoutParams(
            menuWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val maxX = (resources.displayMetrics.widthPixels - menuWidth).coerceAtLeast(0)
            x = (params.x - menuWidth - (MARGIN_DP * density).roundToInt()).coerceIn(0, maxX)
            y = params.y.coerceAtLeast(0)
        }
        runCatching {
            windowManager.addView(container, menuParams)
            menuView = container
            mainHandler.postAtTime({ dismissMenu() }, MENU_TOKEN, android.os.SystemClock.uptimeMillis() + MENU_TIMEOUT_MS)
        }
    }

    private fun dismissMenu() {
        mainHandler.removeCallbacksAndMessages(MENU_TOKEN)
        menuView?.let { runCatching { windowManager.removeView(it) } }
        menuView = null
    }

    private companion object {
        const val NOTIFICATION_ID = 1001
        const val BALL_SIZE_DP = 52
        const val MARGIN_DP = 8
        const val TOUCH_SLOP_PX = 12f
        const val LONG_PRESS_MS = 500L
        const val MENU_WIDTH_DP = 156
        const val MENU_PADDING_DP = 10
        const val MENU_RADIUS_DP = 12f
        const val MENU_TIMEOUT_MS = 5000L
        const val MENU_TOKEN = "capture_menu"

        /** 与应用主色一致（`Color.kt` 的 Primary #315C49）。 */
        const val OVERLAY_COLOR = 0xFF315C49.toInt()

        const val HUD_PADDING_DP = 12
        const val HUD_RADIUS_DP = 8f
        const val HUD_TOP_DP = 96
        const val HUD_DURATION_MS = 1_600L
        const val HUD_TOKEN = "hud"

        /** 隐藏浮层后等一帧再截图，避免首帧仍带悬浮球。 */
        const val OVERLAY_HIDE_SETTLE_MS = 120L
    }
}