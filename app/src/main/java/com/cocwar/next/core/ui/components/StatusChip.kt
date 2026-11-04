package com.cocwar.next.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import com.cocwar.next.core.ui.theme.CocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/** 状态语气（UI-DESIGN-SPEC 2.2 色彩规则 / 9 状态设计）。 */
enum class StatusTone {
    /** 中性：未开始/普通信息。 */
    Neutral,

    /** 成功/正常：注意不要滥用绿色。 */
    Positive,

    /** 提醒：需要关注但非错误。 */
    Warning,

    /** 错误/危险：删除、校验失败。 */
    Danger,

    /** 信息提示。 */
    Info,

    /** 选中态：轻量主色容器，不做强烈填充。 */
    Selected,
}

/**
 * 状态标签（UI-DESIGN-SPEC 8 / 2.2 规则 7）。
 *
 * 状态**同时**通过文字（必要）与可选图标表达，不允许只靠颜色；
 * 颜色只使用语义 Token，禁止在调用处传十六进制。
 */
@Composable
fun StatusChip(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val palette = tone.palette(colors, MaterialTheme.colorScheme)

    Row(
        modifier = modifier
            .heightIn(min = sizes.chipHeight)
            .background(color = palette.container, shape = LocalCocWarShapes.current.tag)
            .padding(horizontal = spacing.x2, vertical = spacing.x1)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(sizes.iconSmall),
                tint = palette.content,
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = palette.content,
        )
    }
}

private data class ChipPalette(val container: Color, val content: Color)

private fun StatusTone.palette(
    colors: CocWarColors,
    scheme: androidx.compose.material3.ColorScheme,
): ChipPalette = when (this) {
    StatusTone.Neutral -> ChipPalette(colors.surfaceSecondary, colors.textSecondary)
    StatusTone.Positive -> ChipPalette(colors.successContainer, colors.onSuccessContainer)
    StatusTone.Warning -> ChipPalette(colors.warningContainer, colors.onWarningContainer)
    StatusTone.Danger -> ChipPalette(colors.errorContainer, colors.onErrorContainer)
    StatusTone.Info -> ChipPalette(colors.infoContainer, colors.onInfoContainer)
    StatusTone.Selected -> ChipPalette(
        scheme.primaryContainer,
        scheme.onPrimaryContainer,
    )
}
