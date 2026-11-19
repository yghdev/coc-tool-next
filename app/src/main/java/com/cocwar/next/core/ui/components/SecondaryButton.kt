package com.cocwar.next.core.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 次要操作按钮（UI-DESIGN-SPEC v3.0 §8 / §10.1）。
 *
 * 用于「取消 / 切换 / 次级动作」：浅中性底 + 主文字，与唯一 filled 主按钮形成
 * 「主 → 次 → 文字」三级层级；高度、触控区域与 [PrimaryButton] 一致，并排时对齐。
 *
 * 不画 1px 描边：描边在暖砂底上容易显脏，浅色填充更接近大厂工具类应用的次级按钮。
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
    val colors = LocalCocWarColors.current
    val interactionSource = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .pressScale(interactionSource)
            .heightIn(min = sizes.buttonHeight),
        enabled = enabled,
        shape = LocalCocWarShapes.current.button,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colors.surfaceSecondary,
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        contentPadding = PaddingValues(horizontal = spacing.x5, vertical = spacing.x3),
        interactionSource = interactionSource,
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(sizes.iconMedium),
                tint = LocalContentColor.current,
            )
            Spacer(modifier = Modifier.width(spacing.x2))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            // 大字号下单行防裁（P0 复查项）。
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
