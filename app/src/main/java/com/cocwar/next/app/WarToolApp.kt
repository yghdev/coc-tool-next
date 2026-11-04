package com.cocwar.next.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.cocwar.next.feature.home.HomeScreen
import com.cocwar.next.feature.settings.SettingsScreen
import kotlinx.serialization.Serializable

/**
 * 类型安全路由（PRD 9.1：Navigation Compose + 类型安全路由，2.8+）。
 *
 * 路由是 `@Serializable` 类型而不是字符串：路由拼错、参数漏传在编译期就报错。
 * 本阶段只有首页与设置页两个目的地，没有参数，因此用 `data object`。
 */
@Serializable
data object HomeRoute

@Serializable
data object SettingsRoute

/**
 * 应用导航壳。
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
                )
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                )
            }
        }
    }
}
