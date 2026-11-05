package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 一级导航项（UI-DESIGN-SPEC 6.1：轻量底部导航）。
 *
 * 四项固定：首页 / 战争 / 成员 / 更多，对应 PRD 的信息架构；
 * 图标 + 文字同时表达，选中态用颜色 + `NavigationBarItem` 的指示器，
 * 不只用颜色区分（spec 2.2 规则 7）。
 */
enum class AppBottomNavDestination(
    val labelRes: Int,
    val icon: ImageVector,
) {
    HOME(com.cocwar.next.R.string.nav_home, Icons.Outlined.Home),
    WARS(com.cocwar.next.R.string.nav_wars, Icons.Outlined.List),
    MEMBERS(com.cocwar.next.R.string.nav_members, Icons.Outlined.Person),
    MORE(com.cocwar.next.R.string.nav_more, Icons.Filled.MoreVert),
}

/**
 * 底部导航栏（spec 6.1）。
 *
 * 不使用 M3 默认的 80dp 高度硬编码，交给 `NavigationBar` 自身的 token；
 * 每个 item 的触控区由 `NavigationBarItem` 保证 ≥48dp（spec 10.1）。
 */
@Composable
fun AppBottomBar(
    selected: AppBottomNavDestination,
    onSelect: (AppBottomNavDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = LocalCocWarSizes.current
    NavigationBar(modifier = modifier) {
        AppBottomNavDestination.entries.forEach { destination ->
            NavigationBarItem(
                selected = destination == selected,
                onClick = { if (destination != selected) onSelect(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = null,
                        modifier = Modifier.size(sizes.iconLarge),
                    )
                },
                label = { Text(text = stringResource(destination.labelRes)) },
                alwaysShowLabel = true,
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}
