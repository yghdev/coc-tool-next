package com.cocwar.next.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 统计页 Hero 的比率环（PRD FR-4.2「场数 + 进攻率环」）。
 *
 * 只作为 feature 内部视觉组件：颜色/尺寸全部取主题 Token（环轨道用次级面、进度用
 * v2.0 唯一强调色 `accent`（蓝 = 进度语义）、直径由按钮高度 Token 推导），
 * 不引入任何硬编码色值或字号。
 * 读屏语义由调用方传入完整描述（例如「进攻率 62.5%」），图表信息不只靠颜色。
 */
@Composable
internal fun StatsRateRing(
    rate: Double,
    label: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val ringDiameter = sizes.buttonHeight * 2
    val strokeWidth = spacing.x2
    val safeRate = rate.coerceIn(0.0, 1.0)
    val trackColor = colors.surfaceSecondary
    val progressColor = colors.accent
    val valueColor = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .size(ringDiameter)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val arcTopLeft = Offset(strokePx / 2, strokePx / 2)
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = trackColor,
                startAngle = START_ANGLE,
                sweepAngle = FULL_CIRCLE,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = progressColor,
                startAngle = START_ANGLE,
                sweepAngle = FULL_CIRCLE * safeRate.toFloat(),
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = StatsFormat.formatRatio(safeRate),
                style = CocWarNumericStyles.title,
                color = valueColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

private const val START_ANGLE = -90f
private const val FULL_CIRCLE = 360f
