package com.cocwar.next.feature.imports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.model.LinkStatus

/**
 * 预览表的一行（PRD FR-1.5 行表 + FR-1.10 身份标记）。
 *
 * v2.0 形态：**无卡行**（行 + 1px 分隔线由外层画），双行 72dp，信息严格三段：
 * 1. 主信息：序号 + 本场展示名；
 * 2. 次要信息：星数（`StarRating`，6 分制）+ 两刀摘要，看不清楚原样写「看不清」；
 * 3. 状态：身份归属（已有 / 待确认 / 新成员），只用 [StatusChip] 的语义容器色。
 *
 * 整行可点即打开身份编辑弹层（比让用户精确点中 chip 更好按）；
 * 点击语义用 `onClickLabel` 说明动作，读屏不会只念一串数据。
 */
@Composable
internal fun ImportRowCard(
    row: ImportRowUi,
    onEditIdentity: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowTwoLine)
            .clickable(
                onClickLabel = stringResource(R.string.imports_identity_edit),
                onClick = onEditIdentity,
            )
            .padding(vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = stringResource(R.string.imports_row_title, row.rank, row.playerName),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                // 星数统一用 StarRating（spec 5.3）；导入预览的 6 分制总星数。
                if (row.totalStars >= 0) {
                    StarRating(
                        stars = row.totalStars,
                        maxStars = IMPORT_TOTAL_STARS_MAX,
                        starSize = sizes.starSizeCompact,
                        showCount = false,
                    )
                }
                Text(
                    text = rowDetail(row),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IdentityStatusChip(row = row)
    }
}

/**
 * 次要信息：改名提示 + 星数 + 逐刀摘要，用「 · 」拼成一行。
 *
 * 看不清楚（`-1`）与空刀（`0`）用附录 A 的固定说法，不做数字上的猜测。
 */
@Composable
private fun rowDetail(row: ImportRowUi): String {
    val parts = mutableListOf<String>()
    if (row.rawName != row.playerName) {
        parts += stringResource(R.string.imports_raw_name, row.rawName)
    }
    parts += if (row.totalStars < 0) {
        stringResource(R.string.imports_attack_unclear)
    } else {
        stringResource(R.string.imports_stars, row.totalStars)
    }
    row.attacks.forEach { attack -> parts += attackText(attack) }
    return parts.joinToString(separator = " · ")
}

/** 一次进攻：槽位 + 摧毁率（空刀 / 看不清有专门文案，见附录 A）。 */
@Composable
private fun attackText(attack: ImportAttackRowUi): String {
    val slot = stringResource(R.string.imports_attack_slot, attack.order)
    val destruction = when {
        attack.destruction < 0 -> stringResource(R.string.imports_attack_unclear)
        attack.destruction == 0 -> stringResource(R.string.imports_attack_empty)
        else -> stringResource(R.string.imports_attack_destruction, attack.destruction)
    }
    return "$slot $destruction"
}

/** 身份状态：语义色只出现在这一个标签上，行本身保持中性。 */
@Composable
private fun IdentityStatusChip(row: ImportRowUi) {
    val existing = row.identity as? RowIdentityChoice.UseExisting
    val tone = when {
        row.identity is RowIdentityChoice.CreateNew -> StatusTone.Info
        existing != null && (existing.linkStatus == LinkStatus.PENDING || existing.returnSuspected) ->
            StatusTone.Warning

        else -> StatusTone.Selected
    }
    StatusChip(label = identityLabel(row), tone = tone)
}

@Composable
private fun identityLabel(row: ImportRowUi): String = when (val identity = row.identity) {
    is RowIdentityChoice.UseExisting -> when {
        identity.returnSuspected -> stringResource(R.string.imports_identity_short_return)
        identity.linkStatus == LinkStatus.PENDING -> stringResource(R.string.imports_identity_short_pending)
        else -> stringResource(R.string.imports_identity_short_existing)
    }

    is RowIdentityChoice.CreateNew -> stringResource(R.string.imports_identity_short_new)
}

/** 导入预览总星数满分：两刀各 3 星。 */
private const val IMPORT_TOTAL_STARS_MAX = 6