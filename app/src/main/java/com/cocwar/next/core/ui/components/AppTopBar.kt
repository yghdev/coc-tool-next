package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 统一页面标题栏（UI-DESIGN-SPEC 6.3 / 8）。
 *
 * - 左侧为返回（可选）或页面标题；
 * - 右侧只放当前页面相关操作，不堆搜索/设置/更多；
 * - 不使用大面积装饰背景，颜色取主题 surface/onSurface；高度走 [CocWarSizes.topBarHeight]
 *   （56dp，比 M3 默认 64dp 紧凑，减少首屏顶部留白）。
 *
 * @param title 页面标题
 * @param onNavigateBack 非空时显示返回按钮（遵循系统返回行为由调用方处理）
 * @param backContentDescription 返回按钮的无障碍描述
 * @param actions 页面相关操作（IconButton 等）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onNavigateBack: (() -> Unit)? = null,
    backContentDescription: String = "返回",
    /** 返回按钮是否可点；保存中/加载中禁用，避免重复离开（spec 9 Disabled）。 */
    backEnabled: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            if (onNavigateBack != null) {
                // 图标本身 24dp，IconButton 提供 ≥48dp 触控区域。
                IconButton(onClick = onNavigateBack, enabled = backEnabled) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = backContentDescription,
                    )
                }
            }
        },
        actions = actions,
        expandedHeight = LocalCocWarSizes.current.topBarHeight,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}
