package com.cocwar.next.app

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.cocwar.next.core.ui.components.AppBottomBar
import com.cocwar.next.core.ui.components.AppBottomNavDestination
import com.cocwar.next.feature.backup.DataManagementScreen
import com.cocwar.next.feature.cloudsettings.CloudOcrSettingsScreen
import com.cocwar.next.feature.eventdetail.EventDetailScreen
import com.cocwar.next.feature.season.SeasonScreen
import com.cocwar.next.feature.stats.StatsScreen
import com.cocwar.next.feature.eventlist.EventListScreen
import com.cocwar.next.feature.home.HomeScreen
import com.cocwar.next.feature.gallery.ScreenshotGalleryScreen
import com.cocwar.next.feature.guide.GuideScreen
import com.cocwar.next.feature.identity.IdentityScreen
import com.cocwar.next.feature.imports.ImportScreen
import com.cocwar.next.feature.roster.RosterScreen
import com.cocwar.next.feature.settings.ScreenshotToolsScreen
import com.cocwar.next.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

/**
 * 类型安全路由（PRD 9.1：Navigation Compose + 类型安全路由，2.8+）。
 *
 * 路由是 `@Serializable` 类型而不是字符串：路由拼错、参数漏传在编译期就报错。
 */
@Serializable
data object HomeRoute

@Serializable
data object EventListRoute

@Serializable
data object ImportRoute

@Serializable
data class EventDetailRoute(val eventId: String)

/** 统计三视图（总览 / 成员数据 / 预警）。 */
@Serializable
data object StatsRoute

/** 联赛赛季视图（某年某月 1~7 场）。 */
@Serializable
data class SeasonRoute(val year: Int, val month: Int)

/** 花名册（FR-6.1–6.5 / 6.8 / 6.9）。 */
@Serializable
data object RosterRoute

/** 成员身份管理（FR-6.6 / 6.7 / 6.10）。 */
@Serializable
data object IdentityRoute

/** 云端 OCR 配置（M4 可选云通道）。 */
@Serializable
data object CloudOcrSettingsRoute

@Serializable
data object SettingsRoute

/** 设置 → 数据管理（备份导出/导入）。 */
@Serializable
data object DataManagementRoute

/** 设置 → 使用说明（PRD FR-12 唯一入口）。 */
@Serializable
data object GuideRoute

/** 设置 → 截图工具（悬浮球 / 无障碍截屏 / 图库入口）。 */
@Serializable
data object ScreenshotToolsRoute

/** 设置 → 截图工具 → 截图图库（PRD FR-11.5）。 */
@Serializable
data object ScreenshotGalleryRoute

/**
 * 应用导航壳（阶段二：首页 / 列表 / 导入 / 详情 / 设置）。
 *
 * 屏幕内容都放在 [Surface] 里，避免页面切换时透出窗口底色。
 */
@Composable
fun WarToolApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val selectedTab = backStackEntry?.destination?.bottomNavDestination()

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
                            navController.navigate(ImportRoute) { launchSingleTop = true }
                        },
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding()),
            ) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenImport = { navController.navigate(ImportRoute) },
                    onOpenStats = { navController.navigate(StatsRoute) },
                )
            }
            composable<EventListRoute> {
                // 一级 tab：无返回箭头，靠底部导航切换（spec 6.2 / 6.3）。
                EventListScreen(
                    onOpenImport = { navController.navigate(ImportRoute) },
                    onOpenDetail = { eventId ->
                        navController.navigate(EventDetailRoute(eventId))
                    },
                    onOpenSeason = { year, month ->
                        navController.navigate(SeasonRoute(year, month))
                    },
                )
            }
            composable<ImportRoute> {
                ImportScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenCloudSettings = { navController.navigate(CloudOcrSettingsRoute) },
                    onImported = { eventId ->
                        // 保存成功后直接进入详情；导入草稿不应留在返回栈里。
                        navController.navigate(EventDetailRoute(eventId)) {
                            popUpTo(ImportRoute) { inclusive = true }
                        }
                    },
                )
            }
            composable<RosterRoute> {
                // 一级 tab：无返回箭头。
                RosterScreen(
                    onOpenCloudSettings = { navController.navigate(CloudOcrSettingsRoute) },
                )
            }
            composable<StatsRoute> {
                StatsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenEventDetail = { eventId ->
                        navController.navigate(EventDetailRoute(eventId))
                    },
                    onOpenPendingCorrection = { _ ->
                        // FR-4.6：待确认横幅进入 M3 的成员身份页（默认「待确认」tab）。
                        navController.navigate(IdentityRoute)
                    },
                    onOpenImport = { navController.navigate(ImportRoute) },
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
                )
            }
            composable<IdentityRoute> {
                IdentityScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<CloudOcrSettingsRoute> {
                CloudOcrSettingsScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<SettingsRoute> {
                // 一级 tab「更多」：无返回箭头。
                SettingsScreen(
                    onOpenGuide = { navController.navigate(GuideRoute) },
                    onOpenScreenshotTools = { navController.navigate(ScreenshotToolsRoute) },
                    onOpenDataManagement = { navController.navigate(DataManagementRoute) },
                    onOpenIdentity = { navController.navigate(IdentityRoute) },
                    onOpenCloudOcr = { navController.navigate(CloudOcrSettingsRoute) },
                )
            }
            composable<ScreenshotToolsRoute> {
                ScreenshotToolsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenGallery = { navController.navigate(ScreenshotGalleryRoute) },
                )
            }
            composable<ScreenshotGalleryRoute> {
                ScreenshotGalleryScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<GuideRoute> {
                GuideScreen(onNavigateBack = { navController.popBackStack() })
            }
            composable<DataManagementRoute> {
                DataManagementScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
            }
        }
    }
}

/** 当前 destination → 一级导航项；非一级页面返回 null（不显示底部栏）。 */
private fun NavDestination.bottomNavDestination(): AppBottomNavDestination? = when {
    hasRoute<HomeRoute>() -> AppBottomNavDestination.HOME
    hasRoute<EventListRoute>() -> AppBottomNavDestination.WARS
    hasRoute<RosterRoute>() -> AppBottomNavDestination.MEMBERS
    hasRoute<SettingsRoute>() -> AppBottomNavDestination.MORE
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
        AppBottomNavDestination.HOME -> HomeRoute
        AppBottomNavDestination.WARS -> EventListRoute
        AppBottomNavDestination.MEMBERS -> RosterRoute
        AppBottomNavDestination.MORE -> SettingsRoute
    }
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
