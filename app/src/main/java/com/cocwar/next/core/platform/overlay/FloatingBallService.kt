package com.cocwar.next.core.platform.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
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
import android.widget.TextView
import com.cocwar.next.R
import com.cocwar.next.core.platform.AndroidGameLauncher
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import kotlin.math.abs
import kotlin.math.roundToInt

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

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
        windowManager = getSystemService(WindowManager::class.java)
        addBall()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        ball?.let { view -> runCatching { windowManager.removeView(view) } }
        ball = null
        super.onDestroy()
    }

    private fun addBall() {
        if (!Settings.canDrawOverlays(this)) return
        if (ball != null) return
        val size = (BALL_SIZE_DP * resources.displayMetrics.density).roundToInt()
        val view = FrameLayout(this).apply {
            addView(buildBallContent(size), FrameLayout.LayoutParams(size, size))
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

    private fun buildBallContent(size: Int): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = getString(R.string.floating_ball_label)
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(OVERLAY_COLOR)
                setStroke((density).roundToInt(), Color.argb(90, 255, 255, 255))
            }
            // 无障碍：读屏只播报用途，不播报「战」字。
            contentDescription = getString(R.string.floating_ball_description)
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
                    captureScreenshot()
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

    private fun captureScreenshot() {
        ScreenshotAccessibilityService.instance?.capture { result ->
            val text = if (result) {
                getString(R.string.capture_result_ok)
            } else {
                getString(R.string.capture_result_failed)
            }
            android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show()
        } ?: android.widget.Toast.makeText(
            this,
            getString(R.string.capture_service_disabled),
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.floating_ball_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { description = getString(R.string.floating_ball_channel_description) },
            )
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle(getString(R.string.floating_ball_notification_title))
            .setContentText(getString(R.string.floating_ball_notification_text))
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "floating_ball"
        const val NOTIFICATION_ID = 1001
        const val BALL_SIZE_DP = 52
        const val MARGIN_DP = 8
        const val TOUCH_SLOP_PX = 12f
        const val LONG_PRESS_MS = 500L

        /** 与应用主色一致（`Color.kt` 的 Primary #315C49）。 */
        const val OVERLAY_COLOR = 0xFF315C49.toInt()
    }
}
