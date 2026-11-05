package com.cocwar.next.feature.imports

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarShapes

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
    is ImportFailure.Commit -> stringResource(
        R.string.imports_failure_commit,
        failure.detail ?: stringResource(R.string.imports_failure_commit_unknown),
    )
}

/** 失败标题（解析失败 / 保存校验未通过 / 操作失败）。 */
@Composable
internal fun importFailureTitle(failure: ImportFailure): String = when (failure) {
    is ImportFailure.Parse -> stringResource(R.string.imports_failure_parse_title)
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
}

/**
 * 失败卡片：错误色容器 + 标题 + 逐条原因。
 *
 * 只做展示，不含操作按钮；按钮由各页面自己给（解析失败回输入态、保存失败回预览）。
 */
@Composable
internal fun ImportFailureCard(
    failure: ImportFailure,
    modifier: Modifier = Modifier,
) {
    val messages = when (failure) {
        is ImportFailure.Parse -> failure.messages
        is ImportFailure.Validation -> failure.messages
        else -> listOf(importFailureMessage(failure))
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = LocalCocWarShapes.current.card,
    ) {
        Column(modifier = Modifier.padding(horizontal = LocalSpacing.current.x4, vertical = LocalSpacing.current.x3)) {
            Text(
                text = importFailureTitle(failure),
                style = MaterialTheme.typography.titleSmall,
            )
            messages.filter { it.isNotBlank() }.forEach { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = LocalSpacing.current.x1),
                )
            }
            if (failure is ImportFailure.Parse) {
                Text(
                    text = stringResource(R.string.imports_failure_parse_detail),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = LocalSpacing.current.x1),
                )
            }
        }
    }
}
