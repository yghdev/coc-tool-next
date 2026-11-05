package com.cocwar.next.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 星数展示（UI-DESIGN-SPEC 5.3）。
 *
 * 星星是产品的核心视觉符号：
 * - 尺寸/间距/颜色统一由 Token 控制，所有页面不得自定义星星样式；
 * - 实心=已获得，空心轮廓=未获得（同时有形状区分，不只依赖颜色）；
 * - 数字文本与星数同源，使用等宽数字；
 * - **必须区分「原始攻击星数」与「有效贡献星数」**：调用方用 [label] 明确标注，
 *   不允许只靠颜色让用户猜口径。
 *
 * @param stars 当前星数（0..maxStars，超出自动收敛）
 * @param maxStars 满分星数，默认 3；成员「本场总星数」为 6（两刀 × 3 星）
 * @param label 口径标签，例如「有效贡献」「原始攻击星数」
 * @param showCount 是否显示「x / max」数字文本
 */
@Composable
fun StarRating(
    stars: Int,
    modifier: Modifier = Modifier,
    maxStars: Int = 3,
    label: String? = null,
    starSize: Dp = LocalCocWarSizes.current.starSize,
    showCount: Boolean = true,
) {
    require(maxStars in 1..6) { "maxStars 必须在 1..6：$maxStars" }
    val safeStars = stars.coerceIn(0, maxStars)
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val starStrokeWidth = LocalCocWarSizes.current.starStrokeWidth
    val description = buildString {
        if (label != null) append(label).append("：")
        append(safeStars).append(" / ").append(maxStars).append(" 星")
    }
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
        Canvas(modifier = Modifier.size(width = starSize * maxStars, height = starSize)) {
            val step = size.width / maxStars
            for (index in 0 until maxStars) {
                val centerX = step * index + step / 2f
                val centerY = size.height / 2f
                val radius = size.height / 2f
                drawStar(
                    center = Offset(centerX, centerY),
                    outerRadius = radius,
                    color = if (index < safeStars) colors.star else colors.starEmpty,
                    filled = index < safeStars,
                    strokeWidthPx = starStrokeWidth.toPx(),
                )
            }
        }
        if (showCount) {
            Text(
                text = "$safeStars / $maxStars",
                style = CocWarNumericStyles.label,
                color = colors.textSecondary,
            )
        }
    }
}

private fun DrawScope.drawStar(
    center: Offset,
    outerRadius: Float,
    color: androidx.compose.ui.graphics.Color,
    filled: Boolean,
    strokeWidthPx: Float,
) {
    val path = starPath(center, outerRadius)
    if (filled) {
        drawPath(path = path, color = color)
    } else {
        drawPath(
            path = path,
            color = color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = strokeWidthPx),
        )
    }
}

private fun starPath(center: Offset, outerRadius: Float): Path {
    val innerRadius = outerRadius * INNER_RADIUS_RATIO
    val path = Path()
    val points = 5
    for (index in 0 until points * 2) {
        val radius = if (index % 2 == 0) outerRadius else innerRadius
        val angle = -PI / 2 + index * PI / points
        val x = center.x + (radius * cos(angle)).toFloat()
        val y = center.y + (radius * sin(angle)).toFloat()
        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private const val INNER_RADIUS_RATIO = 0.46f
