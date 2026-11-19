package com.cocwar.next.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 可复用月份选择器（PRD FR-2.2 / FR-4.1 / FR-5.1）。
 *
 * 关键产品行为：
 * - **空月份可选**：只生成 1–12 网格，不查询是否有数据、不隐藏月份、不自动回落到有数据的月份；
 * - 年份可上下翻，月份始终以 1–12 网格展示；
 * - 具体文案由调用方传入（战报列表 / 统计 / 赛季上下文不同），组件本身不含业务字符串。
 *
 * 这是列表页与统计页共用的唯一月份选择交互，避免两处各写一套。
 */
@Composable
fun MonthPickerDialog(
    initialYear: Int,
    initialMonth: Int,
    onMonthSelected: (year: Int, month: Int) -> Unit,
    onDismissRequest: () -> Unit,
    title: String,
    closeLabel: String,
    previousYearContentDescription: String,
    nextYearContentDescription: String,
    yearLabel: (Int) -> String,
    monthLabel: (Int) -> String,
) {
    var year by rememberSaveable { mutableIntStateOf(initialYear) }
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current

    AlertDialog(
        onDismissRequest = onDismissRequest,
        containerColor = LocalCocWarColors.current.surfaceElevated,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x3)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(
                        onClick = { year -= 1 },
                        modifier = Modifier
                            .heightIn(min = sizes.minTouchTarget)
                            .semantics { contentDescription = previousYearContentDescription },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = yearLabel(year),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    IconButton(
                        onClick = { year += 1 },
                        modifier = Modifier
                            .heightIn(min = sizes.minTouchTarget)
                            .semantics { contentDescription = nextYearContentDescription },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                (1..12).chunked(4).forEach { months ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                    ) {
                        months.forEach { month ->
                            val selected = year == initialYear && month == initialMonth
                            MonthCell(
                                label = monthLabel(month),
                                selected = selected,
                                modifier = Modifier.weight(1f),
                                onClick = { onMonthSelected(year, month) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(
                    text = closeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        shape = LocalCocWarShapes.current.cardEmphasis,
        textContentColor = colors.textSecondary,
    )
}

@Composable
private fun MonthCell(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        colors.surfaceSecondary
    }
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        colors.textPrimary
    }
    Text(
        text = label,
        modifier = modifier
            .heightIn(min = sizes.minTouchTarget)
            .clip(shapes.tag)
            .background(color = container, shape = shapes.tag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(vertical = LocalSpacing.current.x3)
            .semantics { contentDescription = label },
        style = MaterialTheme.typography.bodyMedium,
        color = content,
        textAlign = TextAlign.Center,
    )
}
