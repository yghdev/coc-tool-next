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
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 主要操作按钮（UI-DESIGN-SPEC 8 / 10.1）。
 *
 * - 默认 [PrimaryButtonTone.Filled]：墨玉（secondary）填充，浅色主题深玉底白字、深色主题浅玉底深字，
 *   只用于页面最重要的一个动作（每屏最多一个 filled 主按钮）；
 * - [PrimaryButtonTone.Tonal]：浅玉容器 + 深玉文字，用于二级页的主操作——与中性次按钮同属浅色系，
 *   避免「深绿大块 + 浅灰大块」并排造成层级噪音；
 * - 高度 ≥48dp、胶囊圆角、触控区域达标；
 * - 按下有 0.98 缩放反馈；loading 时禁用点击并显示进度，避免重复提交。
 *
 * @param loading 加载中：按钮自动 disabled，显示进度替换前置图标
 * @param leadingIcon 可选前置图标（纯装饰，contentDescription 由文字承担）
 * @param fillMaxWidth 是否占满父容器宽度（移动端主操作常用）
 */
/** 主按钮的强调级别（UI-DESIGN-SPEC v3.3 §8）。 */
enum class PrimaryButtonTone {
    /** 一级页 / 完成流程的最高强调：墨玉 filled。 */
    Filled,

    /** 二级页的浅色主操作：浅玉容器 + 深玉文字。 */
    Tonal,
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    fillMaxWidth: Boolean = false,
    tone: PrimaryButtonTone = PrimaryButtonTone.Filled,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (fillMaxWidth) Modifier.fillMaxWidth() else Modifier)
            .pressScale(interactionSource)
            .heightIn(min = sizes.buttonHeight)
            .semantics { if (loading) stateDescription = "正在处理" },
        enabled = enabled && !loading,
        shape = LocalCocWarShapes.current.button,
        interactionSource = interactionSource,
        colors = ButtonDefaults.buttonColors(
            containerColor = when (tone) {
                PrimaryButtonTone.Filled -> MaterialTheme.colorScheme.secondary
                PrimaryButtonTone.Tonal -> colors.accentContainer
            },
            contentColor = when (tone) {
                PrimaryButtonTone.Filled -> MaterialTheme.colorScheme.onSecondary
                PrimaryButtonTone.Tonal -> colors.onAccentContainer
            },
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
