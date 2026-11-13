package com.cocwar.next.feature.settings

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cocwar.next.R
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 截图工具页（PRD FR-10.3 / FR-11.1 / FR-11.2 / FR-11.5）。
 *
 * 从设置页拆出来独立成页：这几项都是**系统级权限**，说明文字多、状态多，
 * 挤在设置列表里会让设置页无限变长，也让权限说明读不完。
 *
 * 应用只能引导、不能代用户开启权限：
 * - 悬浮球需要「显示在其他应用上层」；
 * - 无障碍截屏必须在系统「无障碍」里手动开启。
 * 状态直接读系统，不落我们的数据库，避免「界面说开着、系统其实关了」。
 */
@Composable
fun ScreenshotToolsScreen(
    onNavigateBack: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    var overlayGranted by remember { mutableStateOf(FloatingBallController.canDrawOverlays(context)) }
    var ballEnabled by remember { mutableStateOf(FloatingBallController.isRunning(context)) }
    var captureEnabled by remember { mutableStateOf(isCaptureServiceEnabled(context)) }
    var captureTestResult by remember { mutableStateOf<String?>(null) }

    // 用户去系统设置里授权/开无障碍后会回到本页：用 remember 缓存会一直显示旧状态，
    // 必须在每次回到前台时重新读系统设置。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = FloatingBallController.canDrawOverlays(context)
                captureEnabled = isCaptureServiceEnabled(context)
                ballEnabled = FloatingBallController.isRunning(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.settings_screenshot_tools_title),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                    vertical = spacing.x4,
                ),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            com.cocwar.next.core.ui.components.SectionHeader(title = stringResource(R.string.settings_floating_ball_section))
            ToggleRow(
                title = stringResource(R.string.settings_floating_ball_title),
                description = stringResource(R.string.settings_floating_ball_description),
                checked = ballEnabled,
                onCheckedChange = { wantOn ->
                    if (wantOn) {
                        if (!FloatingBallController.canDrawOverlays(context)) {
                            // 没权限时先授权；返回后开关状态由 ON_RESUME 重新读取。
                            runCatching {
                                context.startActivity(FloatingBallController.overlayPermissionIntent(context))
                            }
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

            com.cocwar.next.core.ui.components.SectionHeader(title = stringResource(R.string.settings_capture_section))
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
                    runCatching {
                        context.startActivity(FloatingBallController.accessibilitySettingsIntent())
                    }
                },
                fillMaxWidth = true,
            )
            // 自检入口：在系统设置里开完无障碍后，先在这里确认「能截、能存」，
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
            captureTestResult?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = stringResource(R.string.settings_capture_reset_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            com.cocwar.next.core.ui.components.SectionHeader(title = stringResource(R.string.settings_gallery_section))
            SecondaryButton(
                text = stringResource(R.string.settings_gallery_entry),
                onClick = onOpenGallery,
                fillMaxWidth = true,
            )
            Text(
                text = stringResource(R.string.settings_gallery_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

/** 读系统设置判断无障碍服务是否已开启。 */
private fun isCaptureServiceEnabled(context: android.content.Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    val target = "${context.packageName}/${ScreenshotAccessibilityService::class.java.name}"
    return enabled.split(':').any { it.equals(target, ignoreCase = true) }
}
