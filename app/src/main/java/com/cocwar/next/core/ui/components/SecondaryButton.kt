package com.cocwar.next.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 次要操作按钮（UI-DESIGN-SPEC 8 / 10.1）。
 *
 * 用于「取消 / 切换 / 次级动作」：描边 + 主色文字，不与主操作抢视觉焦点。
 * 高度、触控区域与 [PrimaryButton] 一致，保证并排时对齐。
 */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    fillMaxWidth: Boolean = false,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .heightIn(min = sizes.buttonHeight),
        enabled = enabled,
        shape = LocalCocWarShapes.current.button,
        border = BorderStroke(
            width = sizes.borderWidth,
            color = MaterialTheme.colorScheme.outline,
        ),
        contentPadding = PaddingValues(horizontal = spacing.x5, vertical = spacing.x3),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(sizes.iconMedium),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(spacing.x2))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            // 大字号下单行防裁（P0 复查项）。
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
