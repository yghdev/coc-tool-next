package com.cocwar.next.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.toRoute
import com.cocwar.next.core.ui.components.AppBottomBar
import com.cocwar.next.core.ui.components.AppBottomNavDestination
import com.cocwar.next.core.ui.theme.LocalCocWarMotion
import com.cocwar.next.core.ui.theme.pageEnter
import com.cocwar.next.core.ui.theme.pageExit
import com.cocwar.next.core.ui.theme.pagePopEnter
import com.cocwar.next.core.ui.theme.pagePopExit
import com.cocwar.next.core.ui.theme.tabEnter
import com.cocwar.next.core.ui.theme.tabExit
import com.cocwar.next.domain.capture.ScreenshotToolItem
import com.cocwar.next.feature.backup.DataManagementScreen
import com.cocwar.next.feature.eventdetail.EventDetailScreen
import com.cocwar.next.feature.season.SeasonScreen
import com.cocwar.next.feature.stats.StatsScreen
import com.cocwar.next.feature.eventlist.EventListScreen
import com.cocwar.next.feature.dataoverview.DataOverviewScreen
import com.cocwar.next.feature.gallery.ScreenshotGalleryScreen
import com.cocwar.next.feature.trace.TraceViewerScreen
import com.cocwar.next.feature.guide.GuideScreen
import com.cocwar.next.feature.identity.IdentityScreen
import com.cocwar.next.feature.imports.ImportScreen
import com.cocwar.next.feature.roster.MemberDetailScreen
import com.cocwar.next.feature.roster.RosterScreen
import com.cocwar.next.feature.settings.ScreenshotToolsScreen
import com.cocwar.next.feature.settings.SettingsScreen
import com.cocwar.next.feature.settings.OcrKeysScreen
import com.cocwar.next.feature.update.UpdateChannelDialog
import com.cocwar.next.feature.update.UpdatePromptDialog
import com.cocwar.next.feature.update.UpdateViewModel
import kotlinx.serialization.Serializable

/**
 * 应用导航壳（v3.3：战报 / 统计 / 导入 / 成员 / 设置）。
 *
 * 屏幕内容都放在 [Surface] 里，避免页面切换时透出窗口底色。
 */
@Composable
fun WarToolApp(
    modifier: Modifier = Modifier,
    // 截屏完成通知带进来的批次 id（FR-11.7）；null = 普通启动。
    entryBatchId: String? = null,
    // 截屏完成通知的批次类型（WAR / ROSTER）；旧通知没有该 extra 时按 WAR 处理。
    entryBatchKind: String? = null,
    // 入口批次已被导航消费：Activity 据此抹掉 Intent extra，避免旋屏重建重复跳转。
    onEntryBatchConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val selectedTab = backStackEntry?.destination?.bottomNavDestination()

    // 应用内更新（PRD FR-13）：状态挂在导航壳这一层，
    // 否则用户一离开设置页，「已发现新版本」的弹窗与状态就全丢了。
    val updateViewModel: UpdateViewModel = hiltViewModel()
    val updateState by updateViewModel.uiState.collectAsStateWithLifecycle()
    // 渠道选择是纯界面状态：关掉弹窗就结束，不写进 UiState（偏好写入由 ViewModel 负责）。
    var showChannelDialog by rememberSaveable { mutableStateOf(false) }
    // 冷启动自动检查一次：让着「跳过此版本」，失败不打扰。
    LaunchedEffect(Unit) {
        updateViewModel.autoCheckOnce()
        updateViewModel.clearStaleApk()
    }
    // 从「安装未知应用」授权页回来：若已授权，复用已校验的包继续安装（FR-13.3）。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        updateViewModel.retryPendingInstall()
    }

    // FR-11.7：从截屏完成通知进入 → 直达导入页并把批次带过去预选；只消费一次。
    LaunchedEffect(entryBatchId, entryBatchKind) {
        val batchId = entryBatchId ?: return@LaunchedEffect
        if (entryBatchKind == "ROSTER") {
            // 花名册截图不能进战报导入（会被 WAR 过滤成空页），回到花名册页由用户进入批量更新。
            navController.navigate(RosterRoute) { launchSingleTop = true }
        } else {
            navController.navigate(ImportRoute(batchId)) { launchSingleTop = true }
        }
        onEntryBatchConsumed()
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            // 只让底部栏贡献布局高度；状态栏/手势区由各页面自己的 Scaffold 处理，
            // 否则会和页面顶部栏叠加出双份 inset。
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (selectedTab != null) {
                    AppBottomBar(
                        selected = selectedTab,
                        onSelect = { destination ->
                            navController.navigateToTab(destination)
                        },
                        // 中心动作：进入导入页；不改变一级 tab 选中态，导入页本身也不显示底栏。
                        onImport = {
                            navController.navigate(ImportRoute()) { launchSingleTop = true }
                        },
                    )
                }
            },
        ) { innerPadding ->
            // 动效 Token 先在组合作用域读取再捕获进转场 lambda：
            // NavHost 的转场 lambda 不是 @Composable，不能直接读 CompositionLocal（spec 10.6）。
            val motion = LocalCocWarMotion.current
            NavHost(
                navController = navController,
                // v3.3：冷启动落在战报（一级导航第一槽）。
                startDestination = EventListRoute,
                // padding 不消费 inset：显式消费掉底栏已占的那一份，
                // 否则内层各页的 Scaffold 会再叠一次导航栏高度，一级页底部多出一条空白。
                modifier = Modifier
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .consumeWindowInsets(innerPadding),
                // v2.6 §10.6：tab↔tab 近瞬时纯淡变；涉及二级页走 1/8 屏宽滑入 + 淡入，pop 反向。
                enterTransition = {
                    if (initialState.destination.isTopLevel() && targetState.destination.isTopLevel()) {
                        motion.tabEnter()
                    } else {
                        motion.pageEnter()
                    }
                },
                exitTransition = {
                    if (initialState.destination.isTopLevel() && targetState.destination.isTopLevel()) {
                        motion.tabExit()
                    } else {
                        motion.pageExit()
                    }
                },
                popEnterTransition = {
                    if (initialState.destination.isTopLevel() && targetState.destination.isTopLevel()) {
                        motion.tabEnter()
                    } else {
                        motion.pagePopEnter()
                    }
                },
                popExitTransition = {
                    if (initialState.destination.isTopLevel() && targetState.destination.isTopLevel()) {
                        motion.tabExit()
                    } else {
                        motion.pagePopExit()
                    }
                },
            ) {
            composable<EventListRoute> {
                // 一级 tab：无返回箭头，靠底部导航切换（spec 6.2 / 6.3）。
                EventListScreen(
                    onOpenImport = { navController.navigate(ImportRoute()) },
                    onOpenDetail = { eventId ->
                        navController.navigate(EventDetailRoute(eventId))
                    },
                    onOpenSeason = { year, month ->
                        navController.navigate(SeasonRoute(year, month))
                    },
                    // FR-11.6：体检缺项 → 进「截图工具」页并高亮那一项。
                    onOpenCapture = { item ->
                        navController.navigate(ScreenshotToolsRoute(item?.name))
                    },
                )
            }
            composable<ImportRoute> { entry ->
                val route = entry.toRoute<ImportRoute>()
                ImportScreen(
                    onNavigateBack = { navController.popBackStack() },
                    presetBatchId = route.batchId,
                    // PRD FR-7.7：预览页「查看上传行」→ 溯源图查看页。
                    onOpenTrace = { batchId ->
                        navController.navigate(TraceViewerRoute(batchId = batchId))
                    },
                    onImported = { eventId ->
                        // 保存成功后直接进入详情；导入草稿不应留在返回栈里。
                        // 先退出导入页再入详情，等价于原来 popUpTo(ImportRoute) { inclusive = true }。
                        navController.popBackStack()
                        navController.navigate(EventDetailRoute(eventId))
                    },
                )
            }
            composable<RosterRoute> {
                // 一级 tab：无返回箭头。
                RosterScreen(
                    onOpenMemberDetail = { memberId ->
                        navController.navigate(MemberDetailRoute(memberId))
                    },
                    // PRD FR-7.7：花名册批次也能翻回当初上传的行。
                    onOpenTrace = { batchId ->
                        navController.navigate(TraceViewerRoute(batchId = batchId))
                    },
                )
            }
            composable<MemberDetailRoute> { entry ->
                val route = entry.toRoute<MemberDetailRoute>()
                MemberDetailScreen(
                    memberId = route.memberId,
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<StatsRoute> {
                // 一级 tab：无返回箭头（v3.3 由二级页升为一级）。
                StatsScreen(
                    onNavigateBack = null,
                    onOpenEventDetail = { eventId ->
                        navController.navigate(EventDetailRoute(eventId))
                    },
                    onOpenPendingCorrection = { _ ->
                        // FR-4.6：待确认横幅进入 M3 的成员身份页（默认「待确认」tab）。
                        navController.navigate(IdentityRoute)
                    },
                    onOpenImport = { navController.navigate(ImportRoute()) },
                )
            }
            composable<SeasonRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<SeasonRoute>()
                SeasonScreen(
                    year = route.year,
                    month = route.month,
                    onNavigateBack = { navController.popBackStack() },
                    onOpenEventDetail = { eventId ->
                        navController.navigate(EventDetailRoute(eventId))
                    },
                )
            }
            composable<EventDetailRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<EventDetailRoute>()
                EventDetailScreen(
                    eventId = route.eventId,
                    onNavigateBack = { navController.popBackStack() },
                    // PRD FR-7.7：截图来源的场次可以翻回当初上传的行。
                    onOpenTrace = { batchId ->
                        navController.navigate(TraceViewerRoute(batchId = batchId))
                    },
                )
            }
            composable<IdentityRoute> {
                IdentityScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<SettingsRoute> {
                // 一级 tab「设置」：无返回箭头。
                SettingsScreen(
                    updateState = updateState,
                    onCheckUpdate = updateViewModel::manualCheck,
                    onOpenUpdateChannel = { showChannelDialog = true },
                    onOpenGuide = { navController.navigate(GuideRoute) },
                    // 必须传实例：ScreenshotToolsRoute 是 data class，裸写类名在表达式位置会解析成
                    // Companion，导航时会去序列化 Companion → SerializationException 闪退。
                    onOpenScreenshotTools = { navController.navigate(ScreenshotToolsRoute()) },
                    onOpenDataManagement = { navController.navigate(DataManagementRoute) },
                    onOpenDataOverview = { navController.navigate(DataOverviewRoute) },
                    onOpenIdentity = { navController.navigate(IdentityRoute) },
                    onOpenOcrKeys = { navController.navigate(OcrKeysRoute) },
                )
            }
            composable<OcrKeysRoute> {
                OcrKeysScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<ScreenshotToolsRoute> { entry ->
                ScreenshotToolsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenGallery = { navController.navigate(ScreenshotGalleryRoute) },
                    // FR-11.7 兜底：通知权限被拒时，工具页把最近一批直接带进导入页。
                    onOpenImport = { batchId -> navController.navigate(ImportRoute(batchId)) },
                    onOpenRoster = { navController.navigate(RosterRoute) { launchSingleTop = true } },
                    // FR-11.6：从战报页体检带进来的缺项。
                    highlight = screenshotToolItemOf(entry.toRoute<ScreenshotToolsRoute>().highlight),
                )
            }
            composable<ScreenshotGalleryRoute> {
                ScreenshotGalleryScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<TraceViewerRoute> {
                TraceViewerScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<GuideRoute> {
                GuideScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<DataManagementRoute> {
                DataManagementScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            composable<DataOverviewRoute> {
                DataOverviewScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            }

            // FR-13.6 渠道单选：放在设置页打开，数据由导航壳持有。
            if (showChannelDialog) {
                UpdateChannelDialog(
                    current = updateState.channel,
                    onSelect = { channel ->
                        showChannelDialog = false
                        updateViewModel.setChannel(channel)
                    },
                    onDismiss = { showChannelDialog = false },
                )
            }

            // FR-13.4 更新弹窗：跨页面常驻，下载中切页也不会中断提示。
            if (updateState.promptVisible && updateState.manifest != null) {
                UpdatePromptDialog(
                    state = updateState,
                    onInstall = updateViewModel::install,
                    onCancel = updateViewModel::cancelDownload,
                    onOpenPermission = updateViewModel::openInstallPermission,
                    onOpenBrowser = updateViewModel::openInBrowser,
                    onOpenReleaseNotes = updateViewModel::openReleaseNotes,
                    onSkip = updateViewModel::skipVersion,
                    onDismiss = updateViewModel::dismissPrompt,
                )
            }
        }
    }
}

/** 路由参数（枚举名）→ 截图工具页要高亮的体检项；未知值按「不高亮」处理。 */
private fun screenshotToolItemOf(wireName: String?): ScreenshotToolItem? =
    ScreenshotToolItem.entries.firstOrNull { it.name == wireName }

/** 两侧都是一级 tab？tab 之间用近瞬时淡变，其余走页面转场（spec 10.6）。 */
private fun NavDestination.isTopLevel(): Boolean =
    hasRoute<EventListRoute>() ||
        hasRoute<StatsRoute>() ||
        hasRoute<RosterRoute>() ||
        hasRoute<SettingsRoute>()

/** 当前 destination → 一级导航项；非一级页面返回 null（不显示底部栏）。 */
private fun NavDestination.bottomNavDestination(): AppBottomNavDestination? = when {
    hasRoute<EventListRoute>() -> AppBottomNavDestination.WARS
    hasRoute<StatsRoute>() -> AppBottomNavDestination.STATS
    hasRoute<RosterRoute>() -> AppBottomNavDestination.MEMBERS
    hasRoute<SettingsRoute>() -> AppBottomNavDestination.SETTINGS
    else -> null
}

/**
 * 一级导航切换（spec 6.2：避免不必要的页面重建）。
 *
 * 清掉中间页面并保存/恢复各 tab 的滚动位置；重复点当前 tab 不重复入栈。
 */
private fun NavHostController.navigateToTab(
    destination: AppBottomNavDestination,
) {
    val route: Any = when (destination) {
        AppBottomNavDestination.WARS -> EventListRoute
        AppBottomNavDestination.STATS -> StatsRoute
        AppBottomNavDestination.MEMBERS -> RosterRoute
        AppBottomNavDestination.SETTINGS -> SettingsRoute
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}