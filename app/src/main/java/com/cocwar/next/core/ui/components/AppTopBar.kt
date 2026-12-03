package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarSizes

/**
 * 统一页面标题栏（UI-DESIGN-SPEC 6.3 / 8）。
 *
 * - 左侧为返回（可选）或页面标题；
 * - 右侧只放当前页面相关操作，不堆搜索/设置/更多；
 * - 标题统一 headlineMedium（22sp / SemiBold / -0.3sp），与规范 §6.3 一致；
 * - 容器与页面底同色（background/onBackground），白色只留给内容卡；高度走 [CocWarSizes.topBarHeight]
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
    /** 顶栏底色；默认与页面底同色。沉浸式页面（全屏看图）可传入深色底。 */
    containerColor: Color = MaterialTheme.colorScheme.background,
    /** 标题与图标颜色；默认跟随页面底。 */
    contentColor: Color = MaterialTheme.colorScheme.onBackground,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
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
            containerColor = containerColor,
            titleContentColor = contentColor,
            navigationIconContentColor = contentColor,
            actionIconContentColor = contentColor,
        ),
    )
}

/**
 * 顶栏动作按钮（UI-DESIGN-SPEC v3.0 §6.3）。
 *
 * 统一 48dp 触控、20dp 图标；视觉比裸 IconButton 更轻，且避免各页面自己写尺寸。
 */
@Composable
fun AppTopBarAction(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    val sizes = LocalCocWarSizes.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(sizes.minTouchTarget),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(sizes.iconMedium),
            tint = tint,
        )
    }
}

/** 顶栏动作（Painter 版）：用于项目自绘图标，尺寸与 [AppTopBarAction] 完全一致。 */
@Composable
fun AppTopBarAction(
    painter: Painter,
    contentDescription: String?,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = LocalContentColor.current,
) {
    val sizes = LocalCocWarSizes.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(sizes.minTouchTarget),
    ) {
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            modifier = Modifier.size(sizes.iconMedium),
            tint = tint,
        )
    }
}
