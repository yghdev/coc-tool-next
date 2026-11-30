package com.cocwar.next.feature.eventlist

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.SettingsEntryPoint
import com.cocwar.next.core.platform.GameLauncher
import com.cocwar.next.core.platform.PlatformEntryPoint
import com.cocwar.next.core.platform.capture.CaptureNotification
import com.cocwar.next.core.platform.capture.CaptureReadinessProbe
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.domain.capture.CaptureNextAction
import com.cocwar.next.domain.capture.ScreenshotToolItem
import com.cocwar.next.domain.capture.decideCaptureLaunch
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 启动失败的一次性提示；两种失败必须能区分（PRD FR-11.6）。 */
internal enum class CaptureEntryMessage {
    /** 悬浮球没能启动（悬浮窗权限被撤销 / 前台服务被系统拒绝）。 */
    BALL_FAILED,

    /** 悬浮球起来了，但游戏没能拉起（多半是本机没装）。 */
    GAME_FAILED,

    /** 无障碍已启用，但系统还没把服务实例重连回来。 */
    ACCESSIBILITY_CONNECTING,
}

/**
 * 战报页顶栏「去截屏」的返回结果：点击动作 + 一次性提示。
 *
 * @param onClick 体检 → 缺权限进工具页高亮 / 齐备启动悬浮球 + 游戏
 * @param message 启动失败提示（null = 没有要说的）
 * @param onMessageDismissed 关闭提示
 */
internal data class CaptureEntry(
    val onClick: () -> Unit,
    val message: CaptureEntryMessage?,
    val onMessageDismissed: () -> Unit,
)

/**
 * 战报页顶栏「去截屏」入口（PRD FR-11.6）。
 *
 * 闭环三件事：
 * 1. **体检**：悬浮窗 / 无障碍（启用 + 已连接）/ 游戏 / 通知 —— 读系统，不信本地缓存；
 * 2. **缺项**：不弹串行对话框，直接进「截图工具」页并把缺的那一项高亮（决策来自 domain）；
 * 3. **齐备**：先起悬浮球、再拉游戏，失败用 Snackbar 说明差在哪一步。
 *
 * 通知权限只在**首次**点击时申请；问过就不再弹（记录在 DataStore），
 * 被拒后走工具页的「最近一批 N 张 · 去导入」兜底，不让回程能力一起消失。
 *
 * @param onOpenTools 进「截图工具」页；参数为要高亮的区块，null = 不高亮
 */
@Composable
internal fun rememberCaptureEntry(
    onOpenTools: (ScreenshotToolItem?) -> Unit,
): CaptureEntry {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<CaptureEntryMessage?>(null) }
    val environment = remember(context) { captureEntryEnvironment(context) }

    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // 不直接相信回调参数：用户可能刚在系统设置里改过，回读一次真实权限。
        if (granted || CaptureNotification.canPost(context)) {
            // 其余项在上一次体检里已确认齐备，这里只补「通知」这一项，接着启动。
            message = startCapture(context, environment.gameLauncher)
        } else {
            // 被拒：不再反复弹，进工具页看兜底卡（那里还能手动重新申请）。
            onOpenTools(ScreenshotToolItem.NOTIFICATION)
        }
    }

    return CaptureEntry(
        onClick = {
            scope.launch {
                val decision = decideCaptureLaunch(
                    CaptureReadinessProbe.read(
                        context = context,
                        gameLauncher = environment.gameLauncher,
                        notificationRequested = environment.isNotificationPrompted(),
                    ),
                )
                when (decision.action) {
                    CaptureNextAction.REQUEST_NOTIFICATION -> {
                        // 先落「问过了」再弹窗：弹窗期间 Activity 被回收也不会重复问。
                        environment.markNotificationPrompted()
                        notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }

                    CaptureNextAction.WAIT_ACCESSIBILITY -> {
                        message = if (awaitAccessibilityConnection()) {
                            startCapture(context, environment.gameLauncher)
                        } else {
                            CaptureEntryMessage.ACCESSIBILITY_CONNECTING
                        }
                    }

                    CaptureNextAction.START_CAPTURE -> {
                        message = startCapture(context, environment.gameLauncher)
                    }

                    else -> onOpenTools(decision.highlight)
                }
            }
        },
        message = message,
        onMessageDismissed = { message = null },
    )
}

/**
 * 齐备后真正启动：**先悬浮球、后游戏**（PRD FR-11.6）。
 *
 * 顺序不能反：游戏起来后悬浮球再出现会盖在游戏上抢一帧焦点，
 * 也让「悬浮球没起来」这种失败变得难以观察。任一步失败都要能说出是哪一步。
 *
 * @return null = 两步都成功；否则为差的那一步
 */
private suspend fun awaitAccessibilityConnection(): Boolean {
    val deadline = android.os.SystemClock.uptimeMillis() + ACCESSIBILITY_CONNECT_TIMEOUT_MS
    while (android.os.SystemClock.uptimeMillis() < deadline) {
        if (ScreenshotAccessibilityService.instance != null) return true
        delay(ACCESSIBILITY_CONNECT_POLL_MS)
    }
    return ScreenshotAccessibilityService.instance != null
}

/** 齐备后真正启动：**先悬浮球、后游戏**（PRD FR-11.6）。 */
private fun startCapture(context: Context, gameLauncher: GameLauncher): CaptureEntryMessage? {
    if (!FloatingBallController.start(context)) return CaptureEntryMessage.BALL_FAILED
    if (!gameLauncher.launch()) return CaptureEntryMessage.GAME_FAILED
    return null
}

/** 一次点击内要用的平台能力 / 偏好句柄；在 remember 里取，避免每次重组都查 Hilt。 */
private const val ACCESSIBILITY_CONNECT_TIMEOUT_MS = 2_500L
private const val ACCESSIBILITY_CONNECT_POLL_MS = 200L

private class CaptureEntryEnvironment(
    val gameLauncher: GameLauncher,
    private val settings: SettingsDataStore,
) {
    suspend fun isNotificationPrompted(): Boolean = settings.captureNotificationPrompted.first()

    suspend fun markNotificationPrompted() {
        settings.markCaptureNotificationPrompted()
    }
}

private fun captureEntryEnvironment(context: Context): CaptureEntryEnvironment {
    val application = context.applicationContext
    return CaptureEntryEnvironment(
        gameLauncher = EntryPointAccessors
            .fromApplication(application, PlatformEntryPoint::class.java)
            .gameLauncher(),
        settings = EntryPointAccessors
            .fromApplication(application, SettingsEntryPoint::class.java)
            .settingsDataStore(),
    )
}