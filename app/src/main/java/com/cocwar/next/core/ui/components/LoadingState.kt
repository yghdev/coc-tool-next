package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 轻量加载状态（UI-DESIGN-SPEC 9「Loading」）。
 *
 * 只使用一个简洁的进度指示 + 一句说明，不用大面积骨架屏；
 * 进度指示器与文字在语义上合并为一个节点，读屏时不会拆成两段。
 *
 * @param message 加载说明，必须说明在加载什么（如「正在读取战报…」）
 * @param compact true 时水平排列、用于列表内联加载；false 时垂直排列、用于页面级加载
 */
@Composable
fun LoadingState(
    modifier: Modifier = Modifier,
    message: String = "正在加载…",
    compact: Boolean = false,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val indicatorSize = if (compact) sizes.iconMedium else sizes.iconLarge + spacing.x2

    // 语义合并：进度指示与说明合成一个可聚焦节点，避免读屏重复播报。
    val semanticsModifier = modifier.semantics(mergeDescendants = true) {}

    if (compact) {
        Row(
            modifier = semanticsModifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            LoadingIndicator(size = indicatorSize)
            LoadingMessage(message = message)
        }
    } else {
        Column(
            modifier = semanticsModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            LoadingIndicator(size = indicatorSize)
            LoadingMessage(message = message)
        }
    }
}

@Composable
private fun LoadingIndicator(size: Dp) {
    val sizes = LocalCocWarSizes.current
    CircularProgressIndicator(
        modifier = Modifier.size(size),
        color = MaterialTheme.colorScheme.secondary,
        strokeWidth = sizes.buttonProgressStroke,
    )
}

@Composable
private fun LoadingMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalCocWarColors.current.textSecondary,
    )
}
