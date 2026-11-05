package com.cocwar.next.feature.eventdetail

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 战报详情页（PRD FR-3.1 ~ FR-3.5 / FR-1.10）。
 *
 * 只做展示与交互；统计、职位覆盖、空刀名单、待确认数都由 [EventDetailViewModel]
 * 走 domain 纯函数算好。导航由 `app/` 层注入，本文件不创建路由。
 *
 * @param eventId 路由传入的战报 id。
 * @param onNavigateBack 返回上一页。
 */
@Composable
fun EventDetailScreen(
    eventId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(eventId) { viewModel.load(eventId) }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var dialog by remember { mutableStateOf<EventDetailDialog?>(null) }

    // FR-3.6：ViewModel 只产出 CSV 文本；写剪贴板与提示都在界面层完成。
    LaunchedEffect(viewModel, context, clipboard) {
        viewModel.csvExports.collect { csv ->
            clipboard.setText(AnnotatedString(csv))
            val lineCount = csv.trimEnd('\n').lines().size
            snackbarHostState.showSnackbar(
                context.getString(R.string.eventdetail_snackbar_csv_copied, lineCount),
            )
        }
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is EventDetailUiEvent.Error ->
                    snackbarHostState.showSnackbar(event.kind.asMessage(context))

                is EventDetailUiEvent.IdentityCorrected -> {
                    val result = snackbarHostState.showSnackbar(
                        message = context.getString(
                            R.string.eventdetail_snackbar_identity_corrected,
                            event.targetName,
                        ),
                        actionLabel = context.getString(R.string.eventdetail_action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoIdentityCorrection(event.snapshot)
                    }
                }

                EventDetailUiEvent.IdentityUndone ->
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.eventdetail_snackbar_identity_undone),
                    )
            }
        }
    }

    EventDetailContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onRenameEvent = { dialog = EventDetailDialog.RenameEvent },
        onEditDate = { dialog = EventDetailDialog.PickDate },
        onOpenMemberActions = { row -> dialog = EventDetailDialog.MemberActions(row) },
        onEditAttack = { row, slot -> dialog = EventDetailDialog.EditAttack(row, slot) },
        onExportCsv = viewModel::exportCsv,
        modifier = modifier,
    )

    EventDetailDialogHost(
        dialog = dialog,
        content = state as? EventDetailUiState.Content,
        onOpenDialog = { dialog = it },
        onRenameEvent = viewModel::renameEvent,
        onUpdateDate = viewModel::updateEventDate,
        onRenameMember = viewModel::renameWarMember,
        onCorrectIdentity = viewModel::correctIdentity,
        onUpdateAttack = viewModel::updateAttack,
    )
}

/** 无状态内容层：便于 Compose 测试渲染头部 / 成员表 / 空刀公示。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EventDetailContent(
    state: EventDetailUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onRenameEvent: () -> Unit,
    onEditDate: () -> Unit,
    onOpenMemberActions: (EventMemberRow) -> Unit,
    onEditAttack: (EventMemberRow, EventAttackSlot) -> Unit,
    modifier: Modifier = Modifier,
    onExportCsv: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = when (state) {
                        is EventDetailUiState.Content -> state.title()
                        else -> stringResource(R.string.eventdetail_title_custom)
                    })
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.eventdetail_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        when (state) {
            EventDetailUiState.Loading -> LoadingState(contentPadding)
            EventDetailUiState.NotFound -> NotFoundState(
                contentPadding = contentPadding,
                onNavigateBack = onNavigateBack,
            )
            is EventDetailUiState.Content -> EventDetailBody(
                content = state,
                contentPadding = contentPadding,
                onRenameEvent = onRenameEvent,
                onEditDate = onEditDate,
                onOpenMemberActions = onOpenMemberActions,
                onEditAttack = onEditAttack,
                onExportCsv = onExportCsv,
            )
        }
    }
}

@Composable
private fun EventDetailBody(
    content: EventDetailUiState.Content,
    contentPadding: PaddingValues,
    onRenameEvent: () -> Unit,
    onEditDate: () -> Unit,
    onOpenMemberActions: (EventMemberRow) -> Unit,
    onEditAttack: (EventMemberRow, EventAttackSlot) -> Unit,
    onExportCsv: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            EventHeaderCard(
                event = content.event,
                memberCount = content.stats.memberCount,
                onRenameEvent = onRenameEvent,
                onEditDate = onEditDate,
            )
        }
        item(key = "stats") { EventDetailStatsCard(stats = content.stats) }
        item(key = "export") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                SecondaryButton(
                    text = stringResource(R.string.eventdetail_export_csv),
                    onClick = onExportCsv,
                    leadingIcon = Icons.Outlined.Share,
                )
            }
        }
        if (content.pendingCount > 0) {
            item(key = "pending") { PendingBanner(pendingCount = content.pendingCount) }
        }
        item(key = "member-header") { EventMemberTableHeader() }
        if (content.rows.isEmpty()) {
            item(key = "members-empty") {
                Text(
                    text = stringResource(R.string.eventdetail_members_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(content.rows, key = { it.warMember.id }) { row ->
            EventMemberTableRow(
                row = row,
                onOpenMemberActions = { onOpenMemberActions(row) },
                onEditAttack = { slot -> onEditAttack(row, slot) },
            )
        }
        item(key = "empty-attackers") { EmptyAttackersSection(emptyAttackers = content.emptyAttackers) }
    }
}

/** 头部（FR-3.1）：类型徽标、可改的战报名与日期、总星数 / 总摧毁率 / 成员数。 */
/** 标题：标准笔名显示「第 N 场」，联赛补上轮次；自定义名原样显示（PRD FR-2.1 / 附录 A）。 */
@Composable
private fun EventDetailUiState.Content.title(): String =
    if (event.type == WarType.LEAGUE) {
        stringResource(R.string.eventdetail_title_league, event.round)
    } else {
        WarNameFormatter.displayName(event.name)
    }

private fun EventDetailError.asMessage(context: Context): String = when (this) {
    EventDetailError.BlankEventName ->
        context.getString(R.string.eventdetail_error_blank_event_name)
    EventDetailError.BlankMemberName ->
        context.getString(R.string.eventdetail_error_blank_member_name)
    is EventDetailError.MemberNameConflict ->
        context.getString(R.string.eventdetail_error_name_conflict, name)
    is EventDetailError.MemberAlreadyInEvent ->
        context.getString(R.string.eventdetail_error_member_already_in_event, name)
    EventDetailError.InvalidDestruction ->
        context.getString(R.string.eventdetail_error_destruction)
    EventDetailError.InvalidOpponentRank ->
        context.getString(R.string.eventdetail_error_opponent)
    EventDetailError.AttackNotPersisted ->
        context.getString(R.string.eventdetail_error_attack_not_persisted)
    EventDetailError.InvalidDate ->
        context.getString(R.string.eventdetail_error_invalid_date)
    EventDetailError.ExportNotLoaded ->
        context.getString(R.string.eventdetail_error_export_not_loaded)
    EventDetailError.ExportEventNotFound ->
        context.getString(R.string.eventdetail_error_export_not_found)
    EventDetailError.ExportFailed ->
        context.getString(R.string.eventdetail_error_export_failed)
    is EventDetailError.OperationFailed -> detail
        ?.takeIf { it.isNotBlank() }
        ?.let { context.getString(R.string.eventdetail_error_operation_failed, it) }
        ?: context.getString(R.string.eventdetail_error_operation_failed_generic)
}
