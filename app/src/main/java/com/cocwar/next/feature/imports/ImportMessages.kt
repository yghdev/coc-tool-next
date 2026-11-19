package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing

/** 失败类型 → 中文文案（界面层唯一映射点，避免在 ViewModel 拼文案）。 */
@Composable
internal fun importFailureMessage(failure: ImportFailure): String = when (failure) {
    ImportFailure.EmptyInput -> stringResource(R.string.imports_failure_empty_input)
    ImportFailure.ClipboardEmpty -> stringResource(R.string.imports_failure_clipboard_empty)
    ImportFailure.ClipboardUnavailable -> stringResource(R.string.imports_failure_clipboard_unavailable)
    ImportFailure.FileRead -> stringResource(R.string.imports_failure_file_read)
    is ImportFailure.Parse -> failure.messages.joinToString(separator = "；")
        .ifBlank { stringResource(R.string.imports_failure_parse_title) }
    is ImportFailure.LeagueMonthFull -> stringResource(R.string.imports_failure_league_full)
    is ImportFailure.Validation -> failure.messages.joinToString(separator = "；")
    is ImportFailure.MemberNameConflict -> stringResource(R.string.imports_failure_member_conflict, failure.name)
    is ImportFailure.DuplicateBatch -> if (failure.ordinal != null) {
        stringResource(R.string.imports_failure_batch_imported, failure.ordinal)
    } else {
        stringResource(R.string.imports_failure_batch_imported_named, failure.eventName)
    }
    is ImportFailure.Commit -> stringResource(
        R.string.imports_failure_commit,
        failure.detail ?: stringResource(R.string.imports_failure_commit_unknown),
    )
}

/** 失败标题（解析失败 / 保存校验未通过 / 操作失败）。 */
@Composable
internal fun importFailureTitle(failure: ImportFailure): String = when (failure) {
    is ImportFailure.Parse -> stringResource(R.string.imports_failure_parse_title)
    is ImportFailure.DuplicateBatch -> stringResource(R.string.imports_failure_batch_title)
    is ImportFailure.Validation,
    is ImportFailure.LeagueMonthFull,
    is ImportFailure.MemberNameConflict,
    -> stringResource(R.string.imports_failure_validation_title)
    else -> stringResource(R.string.imports_failure_generic_title)
}

/** 通道成功提示（读剪贴板 / 读文件）。 */
@Composable
internal fun importNoticeMessage(notice: ImportNotice): String = when (notice) {
    ImportNotice.ClipboardLoaded -> stringResource(R.string.imports_notice_clipboard_loaded)
    is ImportNotice.FileLoaded -> stringResource(R.string.imports_notice_file_loaded, notice.fileName)
    ImportNotice.Recognized -> stringResource(R.string.imports_notice_recognized)
}

/**
 * 失败卡片（UI-DESIGN-SPEC v2.0 §4.4 / §9「Error」）。
 *
 * 结构调整为「白卡 + 错误色头部」：卡片本身仍是 `SectionCard`（可区分于页面底），
 * 只有头部条用 `errorContainer`，**不做整卡红底**——整卡红会让页面显得"处处报错"，
 * 也不利于同一页里并列多个提示。
 */
@Composable
internal fun ImportFailureCard(
    failure: ImportFailure,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    val messages = when (failure) {
        is ImportFailure.Parse -> failure.messages
        is ImportFailure.Validation -> failure.messages
        else -> listOf(importFailureMessage(failure))
    }
    SectionCard(
        modifier = modifier,
        contentPadding = PaddingValues(),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = colors.errorContainer,
            contentColor = colors.onErrorContainer,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
                verticalArrangement = Arrangement.spacedBy(spacing.x1),
            ) {
                Text(
                    text = importFailureTitle(failure),
                    style = MaterialTheme.typography.titleSmall,
                )
                messages.filter { it.isNotBlank() }.forEach { message ->
                    Text(text = message, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (failure is ImportFailure.Parse) {
            Text(
                text = stringResource(R.string.imports_failure_parse_detail),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(horizontal = spacing.x4, vertical = spacing.x3),
            )
        }
    }
}

/**
 * 通道成功条：`successContainer` 底 + `onSuccessContainer` 文字（v2.0 §9「Success」）。
 *
 * 读剪贴板/读文件是轻量成功，用条状提示即可，不做整页成功态；
 * 严重结果（保存成功）走页面跳转，不在这里堆叠。
 */
@Composable
internal fun ImportSuccessStrip(
    message: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.inset,
        color = colors.successContainer,
        contentColor = colors.onSuccessContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = spacing.x3, vertical = spacing.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/**
 * 提示条（警告 / 阻断）：中性白卡里只让状态标签承担颜色。
 *
 * 这样「看不清 N 处」「联赛已满」这类提示不会把整张卡染红，
 * 用户仍然读的是卡片里的正文，色彩只用来分级。
 */
@Composable
internal fun ImportNoticeCard(
    chipLabel: String,
    tone: StatusTone,
    message: String,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier, contentPadding = PaddingValues()) {
        Row(
            modifier = Modifier.padding(horizontal = LocalSpacing.current.x4, vertical = LocalSpacing.current.x3),
            horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusChip(label = chipLabel, tone = tone)
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
