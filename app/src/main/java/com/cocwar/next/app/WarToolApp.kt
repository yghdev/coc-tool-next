package com.cocwar.next.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.cocwar.next.feature.backup.DataManagementScreen
import com.cocwar.next.feature.cloudsettings.CloudOcrSettingsScreen
import com.cocwar.next.feature.eventdetail.EventDetailScreen
import com.cocwar.next.feature.season.SeasonScreen
import com.cocwar.next.feature.stats.StatsScreen
import com.cocwar.next.feature.eventlist.EventListScreen
import com.cocwar.next.feature.home.HomeScreen
import com.cocwar.next.feature.identity.IdentityScreen
import com.cocwar.next.feature.imports.ImportScreen
import com.cocwar.next.feature.roster.RosterScreen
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

/**
 * 应用导航壳（阶段二：首页 / 列表 / 导入 / 详情 / 设置）。
 *
 * 屏幕内容都放在 [Surface] 里，避免页面切换时透出窗口底色。
 */
@Composable
fun WarToolApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    Surface(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenEventList = { navController.navigate(EventListRoute) },
                    onOpenImport = { navController.navigate(ImportRoute) },
                    onOpenStats = { navController.navigate(StatsRoute) },
                    onOpenRoster = { navController.navigate(RosterRoute) },
                )
            }
            composable<EventListRoute> {
                EventListScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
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
                RosterScreen(
                    onNavigateBack = { navController.popBackStack() },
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
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenDataManagement = { navController.navigate(DataManagementRoute) },
                    onOpenIdentity = { navController.navigate(IdentityRoute) },
                    onOpenCloudOcr = { navController.navigate(CloudOcrSettingsRoute) },
                )
            }
            composable<DataManagementRoute> {
                DataManagementScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
