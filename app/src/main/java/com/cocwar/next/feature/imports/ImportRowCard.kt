package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cocwar.next.R
import com.cocwar.next.domain.model.LinkStatus
import kotlin.math.roundToInt
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalCocWarShapes

/**
 * 预览表的一行（PRD FR-1.5 行表 + FR-1.10 身份标记）。
 *
 * 只做展示：点击身份 chip 由外层打开身份编辑弹层。
 */
@Composable
internal fun ImportRowCard(
    row: ImportRowUi,
    onEditIdentity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.card,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
    ) {
        Column(modifier = Modifier.padding(horizontal = LocalSpacing.current.x3, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.imports_row_title, row.rank, row.playerName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (row.rawName != row.playerName) {
                        Text(
                            text = stringResource(R.string.imports_raw_name, row.rawName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (row.totalStars < 0) {
                    Text(
                        text = stringResource(R.string.imports_attack_unclear),
                        style = CocWarNumericStyles.title,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    // 星数统一用 StarRating（spec 5.3）；导入预览的 6 分制总星数。
                    StarRating(
                        stars = row.totalStars,
                        maxStars = IMPORT_TOTAL_STARS_MAX,
                        starSize = LocalCocWarSizes.current.starSizeCompact,
                        showCount = false,
                    )
                    Text(
                        text = starsLabel(row.totalStars),
                        style = CocWarNumericStyles.title,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                row.attacks.forEach { attack -> AttackBadge(attack) }
            }
            IdentityChip(
                row = row,
                onEditIdentity = onEditIdentity,
                modifier = Modifier.padding(top = LocalSpacing.current.x2),
            )
        }
    }
}

@Composable
private fun starsLabel(totalStars: Int): String =
    if (totalStars < 0) {
        stringResource(R.string.imports_attack_unclear)
    } else {
        stringResource(R.string.imports_stars, totalStars)
    }

/** 一次进攻：槽位 + 摧毁率（空刀 / 看不清有专门文案，见附录 A）+ 对手序号（未记录不显示）。 */
@Composable
private fun AttackBadge(attack: ImportAttackRowUi) {
    val slot = stringResource(R.string.imports_attack_slot, attack.order)
    val destruction = when {
        attack.destruction < 0 -> stringResource(R.string.imports_attack_unclear)
        attack.destruction == 0 -> stringResource(R.string.imports_attack_empty)
        else -> stringResource(R.string.imports_attack_destruction, attack.destruction)
    }
    val opponent = attack.opponentRank?.let { stringResource(R.string.imports_opponent, it) }
    Surface(
        shape = LocalCocWarShapes.current.button,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(modifier = Modifier.padding(horizontal = LocalSpacing.current.x2, vertical = LocalSpacing.current.x1)) {
            Text(
                text = "$slot $destruction",
                style = MaterialTheme.typography.bodySmall,
            )
            if (opponent != null) {
                Text(
                    text = " · $opponent",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 身份 chip：已有成员 / 新成员 + 待确认标记 + 建议相似度 + 「另有 N 个相近候选」。 */
@Composable
private fun IdentityChip(
    row: ImportRowUi,
    onEditIdentity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val identity = row.identity
    val pending = identity is RowIdentityChoice.UseExisting && identity.linkStatus == LinkStatus.PENDING
    val containerColor = when {
        identity is RowIdentityChoice.CreateNew -> MaterialTheme.colorScheme.secondaryContainer
        pending -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = when {
        identity is RowIdentityChoice.CreateNew -> MaterialTheme.colorScheme.onSecondaryContainer
        pending -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val secondary = identitySecondaryText(row)
    Surface(
        onClick = onEditIdentity,
        modifier = modifier.heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        shape = LocalCocWarShapes.current.card,
        color = containerColor,
        contentColor = contentColor,
    ) {
        Column(modifier = Modifier.padding(horizontal = LocalSpacing.current.x3, vertical = LocalSpacing.current.x2)) {
            Text(
                text = identityLabel(row),
                style = MaterialTheme.typography.labelLarge,
            )
            if (secondary != null) {
                Text(
                    text = secondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun identityLabel(row: ImportRowUi): String = when (val identity = row.identity) {
    is RowIdentityChoice.UseExisting ->
        if (identity.linkStatus == LinkStatus.PENDING) {
            stringResource(R.string.imports_identity_existing_pending, identity.memberName)
        } else {
            stringResource(R.string.imports_identity_existing, identity.memberName)
        }

    is RowIdentityChoice.CreateNew -> stringResource(R.string.imports_identity_new, identity.canonicalName)
}

@Composable
private fun identitySecondaryText(row: ImportRowUi): String? {
    val parts = mutableListOf<String>()
    val suggestion = row.match.bestSuggestion
    if (row.identity is RowIdentityChoice.CreateNew && suggestion != null) {
        parts += stringResource(
            R.string.imports_identity_suggestion,
            suggestion.canonicalName,
            (suggestion.similarity * 100).roundToInt(),
        )
    }
    if (row.match.alternativeCandidateCount > 0) {
        parts += stringResource(R.string.imports_identity_alternatives, row.match.alternativeCandidateCount)
    }
    return parts.joinToString(separator = " · ").ifEmpty { null }
}

/** 导入预览总星数满分：两刀各 3 星。 */
private const val IMPORT_TOTAL_STARS_MAX = 6
