package com.cocwar.next.feature.season

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.rule.stats.SeasonHeroStats

/**
 * 赛季 Hero（PRD FR-5.2）。
 *
 * 左侧是星数完成环（实际总星数 ÷ 理论最大星数），右侧是三项文字指标：
 * - 满场率：分母是**已录像场次数**，不是固定 7（PRD 6.6）；
 * - 总星数：Σ 各场 `clanTotalStars`（有效贡献，不是逐刀原始星数）；
 * - 已录场次：`N / 7`，不足 7 场如实显示，不补空场次。
 *
 * 环是 feature 内部 Canvas：颜色/尺寸/线宽全部来自主题与尺寸 Token，不写死色值或 dp。
 */
@Composable
internal fun SeasonHeroCard(
    hero: SeasonHeroStats,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.card,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(sizes.borderWidth, colors.border),
    ) {
        Row(
            modifier = Modifier.padding(spacing.x4),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.x4),
        ) {
            StarCompletionRing(
                progress = hero.starCompletion,
                percentText = SeasonFormat.formatRatio(hero.starCompletion),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                StatItem(
                    label = stringResource(R.string.season_hero_full_rate),
                    value = SeasonFormat.formatRatio(hero.fullRoundRate),
                    caption = stringResource(R.string.season_hero_full_rate_caption),
                )
                StatItem(
                    label = stringResource(R.string.season_hero_total_stars),
                    value = hero.totalStars.toString(),
                    caption = stringResource(R.string.season_hero_total_stars_caption),
                )
                StatItem(
                    label = stringResource(R.string.season_hero_recorded),
                    value = hero.recordedRounds.toString(),
                    unit = stringResource(R.string.season_hero_recorded_unit),
                )
            }
        }
    }
}

/**
 * 星数完成环。
 *
 * 环直径与线宽从尺寸 Token 派生（直径 = 状态图标尺寸 × 2、线宽 = 进度线宽 Token），
 * 不引入新的 dp 魔法值；如需独立的环尺寸 Token，应由主题层统一补充。
 */
@Composable
private fun StarCompletionRing(
    progress: Double,
    percentText: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val trackColor = colors.border
    val progressColor = MaterialTheme.colorScheme.primary
    val diameter = sizes.stateIconSize * RING_DIAMETER_TOKEN_FACTOR
    val strokeWidth = sizes.buttonProgressStroke

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = START_ANGLE,
                sweepAngle = FULL_CIRCLE,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
            drawArc(
                color = progressColor,
                startAngle = START_ANGLE,
                sweepAngle = FULL_CIRCLE * progress.coerceIn(0.0, 1.0).toFloat(),
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = percentText,
                style = CocWarNumericStyles.headline,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.season_hero_star_completion),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
        }
    }
}

/** 环直径由尺寸 Token 派生，避免在组件里写新的 dp 值。 */
private const val RING_DIAMETER_TOKEN_FACTOR = 2

private const val START_ANGLE = -90f
private const val FULL_CIRCLE = 360f
