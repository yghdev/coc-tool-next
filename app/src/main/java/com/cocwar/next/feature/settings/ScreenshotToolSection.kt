package com.cocwar.next.feature.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 截图工具设置（PRD FR-10.3 / FR-11.1 / FR-11.2）。
 *
 * 两个开关都是**系统级权限**，应用只能引导、不能代用户开启：
 * - 悬浮球：需要「显示在其他应用上层」，未授权时先跳系统授权页；
 * - 无障碍截屏：必须在系统「无障碍」里手动开启，这里只显示状态并提供入口。
 *
 * 状态直接读系统（`Settings.canDrawOverlays` / `ENABLED_ACCESSIBILITY_SERVICES`），
 * 不落我们的数据库，避免出现「界面说开着、系统其实关了」的不一致。
 */
@Composable
internal fun ScreenshotToolSection(
    onOpenGallery: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    var overlayGranted by remember { mutableStateOf(FloatingBallController.canDrawOverlays(context)) }
    var ballEnabled by remember { mutableStateOf(false) }
    var captureEnabled by remember { mutableStateOf(isCaptureServiceEnabled(context)) }
    var captureTestResult by remember { mutableStateOf<String?>(null) }

    // 关键：用户去系统设置里授权/开无障碍后会返回本页，
    // 用 remember 缓存会一直显示「未开启」，必须在每次回到前台时重新读系统状态。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = FloatingBallController.canDrawOverlays(context)
                captureEnabled = isCaptureServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
        ToggleRow(
            title = stringResource(R.string.settings_floating_ball_title),
            description = stringResource(R.string.settings_floating_ball_description),
            checked = ballEnabled,
            onCheckedChange = { wantOn ->
                if (wantOn) {
                    if (!FloatingBallController.canDrawOverlays(context)) {
                        // 没权限时先授权；返回 App 后开关状态由 `overlayGranted` 重新读取。
                        runCatching { context.startActivity(FloatingBallController.overlayPermissionIntent(context)) }
                        overlayGranted = false
                    } else {
                        ballEnabled = FloatingBallController.start(context)
                    }
                } else {
                    FloatingBallController.stop(context)
                    ballEnabled = false
                }
            },
        )
        Text(
            text = if (overlayGranted) {
                stringResource(R.string.settings_floating_ball_granted)
            } else {
                stringResource(R.string.settings_floating_ball_need_permission)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
            text = if (captureEnabled) {
                stringResource(R.string.settings_capture_enabled)
            } else {
                stringResource(R.string.settings_capture_disabled)
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.minTouchTarget)
                .padding(top = spacing.x2),
        )
        SecondaryButton(
            text = stringResource(R.string.settings_capture_open_settings),
            onClick = {
                runCatching { context.startActivity(FloatingBallController.accessibilitySettingsIntent()) }
            },
            fillMaxWidth = true,
        )
        // 截屏链路的自检入口：在系统设置里开完无障碍后，先在这里确认「能截、能存」，
        // 再去游戏里用悬浮球，避免把「无障碍没开」误判成「截屏不可用」。
        SecondaryButton(
            text = stringResource(R.string.settings_capture_test),
            onClick = {
                val service = ScreenshotAccessibilityService.instance
                if (service == null) {
                    captureTestResult = context.getString(R.string.capture_service_disabled)
                } else {
                    service.capture { ok ->
                        captureTestResult = context.getString(
                            if (ok) R.string.capture_result_ok else R.string.capture_result_failed,
                        )
                    }
                }
            },
            fillMaxWidth = true,
        )
        SecondaryButton(
            text = stringResource(R.string.settings_gallery_entry),
            onClick = onOpenGallery,
            fillMaxWidth = true,
        )
        captureTestResult?.let { message ->
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** 读系统设置判断无障碍服务是否已开启（应用无法自行查询服务实例可靠性）。 */
private fun isCaptureServiceEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    val target = "${context.packageName}/${ScreenshotAccessibilityService::class.java.name}"
    return enabled.split(':').any { it.equals(target, ignoreCase = true) }
}
