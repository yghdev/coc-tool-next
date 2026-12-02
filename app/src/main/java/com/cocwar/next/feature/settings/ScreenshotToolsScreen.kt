package com.cocwar.next.feature.settings

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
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
 * 页面结构（v0.13 视觉精修）：顶部一张概览卡回答「现在能不能截」，
 * 下面按「截屏 → 图库 → 保留期」分组；每张卡片的标题右侧都有状态标签，
 * 缺项仍按 FR-11.6 滚进视野并加描边与说明条。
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
        containerColor = MaterialTheme.colorScheme.background,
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
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            CaptureIntroCard(
                ready = overlayGranted && captureEnabled && ballEnabled,
                statusItems = listOf(
                    CaptureStatusItem(
                        label = stringResource(R.string.settings_floating_ball_section),
                        value = stringResource(
                            if (ballEnabled) R.string.settings_switch_on else R.string.settings_switch_off,
                        ),
                        ready = ballEnabled,
                    ),
                    CaptureStatusItem(
                        label = stringResource(R.string.settings_capture_section),
                        value = stringResource(
                            if (captureEnabled) {
                                R.string.settings_capture_connected
                            } else {
                                R.string.settings_capture_disconnected
                            },
                        ),
                        ready = captureEnabled,
                    ),
                    CaptureStatusItem(
                        label = stringResource(R.string.settings_notification_label),
                        value = stringResource(
                            if (notificationsAllowed) R.string.settings_switch_on else R.string.settings_switch_off,
                        ),
                        ready = notificationsAllowed,
                    ),
                ),
            )

            SectionHeader(title = stringResource(R.string.settings_capture_group))
            // 游戏没装时它排在「截屏」分组第一张：这是所有截屏动作的前提，
            // 但它是只读说明（App 不跳应用商店），所以放在分组里而不是单独一个区块。
            if (!gameInstalled) {
                ToolHighlightSection(
                    item = ScreenshotToolItem.GAME_INSTALL,
                    highlight = highlight,
                    onPositioned = { highlightedSection = it },
                    hint = null,
                ) {
                    SectionCard(title = stringResource(R.string.capture_check_game_missing_title)) {
                        Text(
                            text = stringResource(R.string.capture_check_game_missing_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = LocalCocWarColors.current.textSecondary,
                        )
                    }
                }
            }

            ToolHighlightSection(
                item = ScreenshotToolItem.OVERLAY_BALL,
                highlight = highlight,
                onPositioned = { highlightedSection = it },
                hint = stringResource(R.string.capture_check_overlay_hint),
            ) {
                FloatingBallCard(
                    ballEnabled = ballEnabled,
                    overlayGranted = overlayGranted,
                    onToggle = { wantOn ->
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
            }

            ToolHighlightSection(
                item = ScreenshotToolItem.ACCESSIBILITY_CAPTURE,
                highlight = highlight,
                onPositioned = { highlightedSection = it },
                hint = accessibilityHint(captureEnabled),
            ) {
                AccessibilityCaptureCard(
                    captureEnabled = captureEnabled,
                    testResult = captureTestResult,
                    onOpenSettings = {
                        runCatching {
                            context.startActivity(FloatingBallController.accessibilitySettingsIntent())
                        }
                    },
                    onTest = {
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
                )
            }

            if (!notificationsAllowed) {
                ToolHighlightSection(
                    item = ScreenshotToolItem.NOTIFICATION,
                    highlight = highlight,
                    onPositioned = { highlightedSection = it },
                    hint = stringResource(R.string.capture_check_notification_hint),
                ) {
                    CaptureNotificationCard(
                        requestDenied = notificationRequestDenied,
                        onRequestPermission = {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                    )
                }
            }

            SectionHeader(title = stringResource(R.string.settings_gallery_group))
            GalleryEntryCard(
                latestBatchTitle = latestBatch?.let { batch ->
                    stringResource(
                        if (latestBatchKind == ScreenshotKind.ROSTER) {
                            R.string.capture_notify_blocked_roster
                        } else {
                            R.string.capture_notify_blocked_import
                        },
                        batch.entries.size,
                    )
                },
                latestBatchDescription = latestBatch?.let { stringResource(R.string.capture_latest_batch) },
                onOpenLatestBatch = {
                    latestBatch?.let { batch ->
                        if (latestBatchKind == ScreenshotKind.ROSTER) {
                            onOpenRoster(batch.groupId)
                        } else {
                            onOpenImport(batch.groupId)
                        }
                    }
                },
                onOpenGallery = onOpenGallery,
            )

            SectionHeader(title = stringResource(R.string.settings_retention_section))
            RetentionCard(
                retention = retention,
                onChange = { retentionDialogVisible = true },
            )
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