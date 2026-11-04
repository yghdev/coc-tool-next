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
import com.cocwar.next.feature.eventdetail.EventDetailScreen
import com.cocwar.next.feature.eventlist.EventListScreen
import com.cocwar.next.feature.home.HomeScreen
import com.cocwar.next.feature.imports.ImportScreen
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
                )
            }
            composable<ImportRoute> {
                ImportScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onImported = { eventId ->
                        // 保存成功后直接进入详情；导入草稿不应留在返回栈里。
                        navController.navigate(EventDetailRoute(eventId)) {
                            popUpTo(ImportRoute) { inclusive = true }
                        }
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
            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onOpenDataManagement = { navController.navigate(DataManagementRoute) },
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
