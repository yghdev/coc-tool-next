package com.cocwar.next.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cocwar.next.R
import com.cocwar.next.core.platform.PlatformEntryPoint
import com.cocwar.next.core.platform.capture.CaptureNotification
import com.cocwar.next.core.platform.capture.CaptureReadinessProbe
import com.cocwar.next.core.platform.capture.ScreenshotAccessibilityService
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.platform.capture.ScreenshotGrouping
import com.cocwar.next.core.platform.overlay.FloatingBallController
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.capture.ScreenshotRetention
import com.cocwar.next.domain.capture.ScreenshotToolItem
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 截图工具页（PRD FR-10.3 / FR-11.1 / FR-11.2 / FR-11.5 / FR-11.6 / FR-11.7）。
 *
 * 从设置页拆出来独立成页：这几项都是**系统级权限**，说明文字多、状态多，
 * 挤在设置列表里会让设置页无限变长，也让权限说明读不完。
 *
 * 应用只能引导、不能代用户开启权限：
 * - 悬浮球需要「显示在其他应用上层」；
 * - 无障碍截屏必须在系统「无障碍」里手动开启；
 * - 截屏完成通知（FR-11.7）在 Android 13+ 需要 POST_NOTIFICATIONS，被拒时本页给
 *   「最近一批 N 张 · 去导入」兜底，不让用户因为一条通知丢掉整条回程。
 * 状态直接读系统，不落我们的数据库，避免「界面说开着、系统其实关了」。
 *
 * FR-11.6：战报页「去截屏」体检发现缺项时带 [ScreenshotToolItem] 进来，
 * 本页把缺的那一项滚进视野、加强调色描边并给一条说明条，不再弹一串对话框。
 *
 * @param onOpenImport 带着最近一批截图进导入页（FR-11.7 兜底）；参数为批次 id，null 表示不预选
 * @param highlight 本次要高亮的体检项；null = 从设置页正常进入，不做引导
 */
@Composable
fun ScreenshotToolsScreen(
    onNavigateBack: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenImport: (batchId: String?) -> Unit = {},
    onOpenRoster: (batchId: String?) -> Unit = {},
    highlight: ScreenshotToolItem? = null,
) {
    val context = LocalContext.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val gameLauncher = remember(context) {
        EntryPointAccessors
            .fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .gameLauncher()
    }

    var overlayGranted by remember { mutableStateOf(FloatingBallController.canDrawOverlays(context)) }
    var ballEnabled by remember { mutableStateOf(FloatingBallController.isRunning(context)) }
    var captureEnabled by remember {
        mutableStateOf(CaptureReadinessProbe.isAccessibilityServiceEnabled(context))
    }
    var gameInstalled by remember { mutableStateOf(gameLauncher.isInstalled()) }
    var captureTestResult by remember { mutableStateOf<String?>(null) }

    // FR-11.7 兜底：通知权限被拒时，这里显示最近一批并直接带去导入。
    var notificationsAllowed by remember { mutableStateOf(CaptureNotification.canPost(context)) }
    var notificationRequestDenied by remember { mutableStateOf(false) }
    var latestBatch by remember { mutableStateOf<ScreenshotGroup?>(null) }
    var latestBatchKind by remember { mutableStateOf<ScreenshotKind?>(null) }
    var galleryRefreshKey by remember { mutableStateOf(0) }
    // FR-11.8：保留期存 DataStore；页面持有当前值，选完立即生效。
    var retention by remember { mutableStateOf(ScreenshotRetention.DEFAULT) }
    var retentionDialogVisible by remember { mutableStateOf(false) }
    val retentionSettings = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotRetentionSettings()
    }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        retention = retentionSettings.screenshotRetention.first()
    }
    val gallery = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotGallery()
    }
    val screenshotIndexRepository = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotIndexRepository()
    }
    val notificationPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        // 权限弹窗回来后重新读系统，而不是相信回调参数：用户可能在设置里改过。
        notificationsAllowed = CaptureNotification.canPost(context)
        notificationRequestDenied = !notificationsAllowed
    }
    // 只读一次「最近一批」：真机图库最多几十张，分组在 IO 线程做，不拖页面首帧。
    LaunchedEffect(galleryRefreshKey) {
        latestBatch = withContext(Dispatchers.IO) {
            ScreenshotGrouping.group(gallery.list()).firstOrNull()
        }
        latestBatchKind = latestBatch?.let { batch ->
            runCatching { screenshotIndexRepository.get(batch.groupId)?.kind }.getOrNull()
        }
    }

    // FR-11.6：从战报页「去截屏」带缺项进来，把那一项滚进视野（页面比一屏长）。
    // 用「滚动容器坐标 → 目标坐标」现算，而不是缓存 dp 偏移：页面高度随字体/语言变化。
    val scrollState = rememberScrollState()
    var scrollContainer by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var highlightedSection by remember { mutableStateOf<LayoutCoordinates?>(null) }
    LaunchedEffect(highlight, scrollContainer, highlightedSection) {
        if (highlight == null) return@LaunchedEffect
        val container = scrollContainer ?: return@LaunchedEffect
        val section = highlightedSection ?: return@LaunchedEffect
        val offsetInViewport = container.localPositionOf(section, Offset.Zero).y
        scrollState.animateScrollTo((scrollState.value + offsetInViewport).toInt())
    }

    // 用户去系统设置里授权/开无障碍后会回到本页：用 remember 缓存会一直显示旧状态，
    // 必须在每次回到前台时重新读系统设置。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = FloatingBallController.canDrawOverlays(context)
                captureEnabled = CaptureReadinessProbe.isAccessibilityServiceEnabled(context)
                ballEnabled = FloatingBallController.isRunning(context)
                notificationsAllowed = CaptureNotification.canPost(context)
                gameInstalled = gameLauncher.isInstalled()
                galleryRefreshKey++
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
                .onGloballyPositioned { coordinates -> scrollContainer = coordinates }
                .verticalScroll(scrollState)
                .padding(
                    horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                    vertical = spacing.x4,
                ),
            verticalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            if (!notificationsAllowed) {
                ToolHighlightSection(
                    item = ScreenshotToolItem.NOTIFICATION,
                    highlight = highlight,
                    onPositioned = { highlightedSection = it },
                    hint = stringResource(R.string.capture_check_notification_hint),
                ) {
                    CaptureNotificationFallbackCard(
                        latestBatch = latestBatch,
                        latestBatchKind = latestBatchKind,
                        requestDenied = notificationRequestDenied,
                        onOpenImport = onOpenImport,
                        onOpenRoster = onOpenRoster,
                        onRequestPermission = {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                    )
                }
            }

            if (!gameInstalled) {
                ToolHighlightSection(
                    item = ScreenshotToolItem.GAME_INSTALL,
                    highlight = highlight,
                    onPositioned = { highlightedSection = it },
                    hint = null,
                ) {
                    GameMissingCard()
                }
            }

            ToolHighlightSection(
                item = ScreenshotToolItem.OVERLAY_BALL,
                highlight = highlight,
                onPositioned = { highlightedSection = it },
                hint = stringResource(R.string.capture_check_overlay_hint),
            ) {
                SectionHeader(title = stringResource(R.string.settings_floating_ball_section))
                ToggleRow(
                    title = stringResource(R.string.settings_floating_ball_title),
                    description = stringResource(R.string.settings_floating_ball_description),
                    checked = ballEnabled,
                    onCheckedChange = { wantOn ->
                        if (wantOn) {
                            if (!FloatingBallController.canDrawOverlays(context)) {
                                // 没权限时先授权；返回后开关状态由 ON_RESUME 重新读取。
                                runCatching {
                                    context.startActivity(
                                        FloatingBallController.overlayPermissionIntent(context),
                                    )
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
            }

            ToolHighlightSection(
                item = ScreenshotToolItem.ACCESSIBILITY_CAPTURE,
                highlight = highlight,
                onPositioned = { highlightedSection = it },
                hint = accessibilityHint(captureEnabled),
            ) {
                SectionHeader(title = stringResource(R.string.settings_capture_section))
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.x3),
                ) {
                    SecondaryButton(
                        text = stringResource(R.string.settings_capture_open_settings),
                        onClick = {
                            runCatching {
                                context.startActivity(FloatingBallController.accessibilitySettingsIntent())
                            }
                        },
                        fillMaxWidth = true,
                        modifier = Modifier.weight(1f),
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
                                        if (ok) {
                                            R.string.capture_result_ok
                                        } else {
                                            R.string.capture_result_failed
                                        },
                                    )
                                }
                            }
                        },
                        fillMaxWidth = true,
                        modifier = Modifier.weight(1f),
                    )
                }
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
            }

            SectionHeader(title = stringResource(R.string.settings_gallery_section))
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

            // PRD FR-11.8：截图是识别的原始输入，导入后只剩占空间的作用，
            // 因此给一个保留期；「从不清理」与具体天数并列，用户不必理解「关闭」是什么。
            SectionHeader(title = stringResource(R.string.settings_retention_section))
            SectionCard(title = stringResource(R.string.settings_retention_title)) {
                Text(
                    text = stringResource(R.string.settings_retention_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = sizes.minTouchTarget)
                        .clickable { retentionDialogVisible = true },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (retention.isNever) {
                                R.string.settings_retention_value_never
                            } else {
                                R.string.settings_retention_value
                            },
                            if (retention.isNever) "" else retention.days,
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }

    if (retentionDialogVisible) {
        RetentionPickerDialog(
            current = retention,
            onSelect = { picked ->
                retention = picked
                retentionDialogVisible = false
                scope.launch { retentionSettings.setScreenshotRetention(picked) }
            },
            onDismiss = { retentionDialogVisible = false },
        )
    }
}

/**
 * 无障碍缺项的说明：系统里没启用 vs 启用了但服务没连上，用户要做的事不一样
 * （去开一次 vs 关掉再开一次），文案必须区分。
 */
@Composable
private fun accessibilityHint(accessibilityEnabled: Boolean): String =
    if (accessibilityEnabled) {
        stringResource(R.string.capture_check_service_hint)
    } else {
        stringResource(R.string.capture_check_accessibility_hint)
    }