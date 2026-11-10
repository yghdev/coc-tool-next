package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 主要操作按钮（UI-DESIGN-SPEC 8 / 10.1）。
 *
 * - 只用于页面最重要的一个动作；
 * - 高度 ≥48dp、圆角 8dp、触控区域达标；
 * - loading 时禁用点击并显示进度，避免重复提交。
 *
 * @param loading 加载中：按钮自动 disabled，显示进度替换前置图标
 * @param leadingIcon 可选前置图标（纯装饰，contentDescription 由文字承担）
 * @param fillMaxWidth 是否占满父容器宽度（移动端主操作常用）
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fillMaxWidth: Boolean = false,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = sizes.buttonHeight)
            .semantics { if (loading) stateDescription = "正在处理" },
        enabled = enabled && !loading,
        shape = LocalCocWarShapes.current.button,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = spacing.x5, vertical = spacing.x3),
    ) {
        when {
            loading -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(sizes.buttonProgressSize),
                    color = LocalContentColor.current,
                    strokeWidth = sizes.buttonProgressStroke,
                )
                Spacer(modifier = Modifier.width(spacing.x2))
            }
            leadingIcon != null -> {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.iconMedium),
                )
                Spacer(modifier = Modifier.width(spacing.x2))
            }
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            // 大字号下单行防裁（P0 复查项）；按钮高度是 heightIn，文字增高会撑高按钮。
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
