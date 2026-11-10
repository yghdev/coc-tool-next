package com.cocwar.next.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 当前筛选摘要行（只在**筛选不是页面默认值**时显示一行）。
 *
 * 2026-11-08 起筛选控件收进 [FilterSheet]，页面上只保留这行「现在筛的是什么」；
 * 点整行重新打开筛选，点「清除」回到默认。默认状态下本组件不渲染，不占首屏高度。
 *
 * @param text 当前筛选摘要（如「联赛 · 2026年11月」）
 * @param openContentDescription 整行的无障碍描述
 * @param clearLabel 「清除」按钮文案
 */
@Composable
fun ActiveFilterRow(
    text: String,
    openContentDescription: String,
    clearLabel: String,
    onOpen: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .semantics { contentDescription = openContentDescription }
            .heightIn(min = sizes.minTouchTarget)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_filter_list),
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.iconSmall),
        )
        Spacer(modifier = Modifier.width(spacing.x2))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClear) {
            Text(text = clearLabel, style = MaterialTheme.typography.labelMedium)
        }
    }
}
