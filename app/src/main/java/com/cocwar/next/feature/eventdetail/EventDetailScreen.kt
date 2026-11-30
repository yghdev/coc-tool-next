package com.cocwar.next.feature.eventdetail

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.AppTopBarAction
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter

/**
 * 战报详情页（PRD FR-3.1 ~ FR-3.5 / FR-1.10）。
 *
 * 只做展示与交互；统计、职位覆盖、空刀名单、待确认数都由 [EventDetailViewModel]
 * 走 domain 纯函数算好。导航由 `app/` 层注入，本文件不创建路由。
 *
 * v3.1 版面：暖砂页面底上一列白卡（头部 → 单场统计 → 待确认 → 空刀公示 → 成员明细 → 导出）。
 * 空刀公示排在 40 人成员表之前，用户不必为看「谁没出刀」翻过多屏；导出作为页尾次级操作。
 * 卡片最多一层，卡内只用行 + 1px 分隔线；加载 / 空态复用公共 `LoadingState` / `EmptyState`。
 *
 * @param eventId 路由传入的战报 id。
 * @param onNavigateBack 返回上一页。
 */
@Composable
fun EventDetailScreen(
    eventId: String,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** 查看本场的上传行溯源图（PRD FR-7.7）；null = 未接线，不显示入口。 */
    onOpenTrace: ((batchId: String) -> Unit)? = null,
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

                EventDetailUiEvent.EventDeleted -> {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.eventdetail_deleted_message),
                    )
                    onNavigateBack()
                }

                EventDetailUiEvent.EventDeleteFailed ->
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.eventdetail_delete_failed),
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
        onRequestDelete = { dialog = EventDetailDialog.DeleteEvent },
        onOpenTrace = onOpenTrace,
        onRetry = { viewModel.load(eventId) },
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
        onDeleteEvent = viewModel::deleteEvent,
    )
}

/** 无状态内容层：便于 Compose 测试渲染头部 / 成员表 / 空刀公示。 */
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
    onRequestDelete: () -> Unit = {},
    /** 查看本场的上传行溯源图（PRD FR-7.7）；null = 未接线，不显示入口。 */
    onOpenTrace: ((batchId: String) -> Unit)? = null,
    /** 读取失败时的重试（UI-DESIGN-SPEC §9：错误必须可恢复）。 */
    onRetry: () -> Unit = {},
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = when (state) {
                    is EventDetailUiState.Content -> state.title()
                    else -> stringResource(R.string.eventdetail_title_custom)
                },
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.eventdetail_back),
                actions = {
                    // 左滑删除之外的可见入口（无障碍红线：手势不能是唯一路径）。
                    AppTopBarAction(
                        icon = Icons.Outlined.Delete,
                        contentDescription = stringResource(R.string.eventdetail_delete_action),
                        onClick = onRequestDelete,
                        tint = LocalCocWarColors.current.error,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        when (state) {
            EventDetailUiState.Loading -> EventDetailStateContainer(contentPadding) {
                LoadingState(message = stringResource(R.string.eventdetail_loading))
            }

            EventDetailUiState.NotFound -> EventDetailStateContainer(contentPadding) {
                // 不存在时用中性空态（PRD 空态原则：不出现「加载失败」）。
                EmptyState(
                    title = stringResource(R.string.eventdetail_not_found),
                    description = stringResource(R.string.eventdetail_not_found_hint),
                    actionLabel = stringResource(R.string.eventdetail_back),
                    onAction = onNavigateBack,
                )
            }

            is EventDetailUiState.Failed -> EventDetailStateContainer(contentPadding) {
                ErrorState(
                    title = stringResource(R.string.eventdetail_load_failed),
                    message = state.message,
                    onRetry = onRetry,
                )
            }

            is EventDetailUiState.Content -> EventDetailBody(
                content = state,
                contentPadding = contentPadding,
                onRenameEvent = onRenameEvent,
                onEditDate = onEditDate,
                onOpenMemberActions = onOpenMemberActions,
                onEditAttack = onEditAttack,
                onExportCsv = onExportCsv,
                onOpenTrace = onOpenTrace?.let { open ->
                    state.traceBatchId?.let { batchId -> { open(batchId) } }
                },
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
    onOpenTrace: (() -> Unit)? = null,
) {
    val spacing = LocalSpacing.current
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(
            start = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
            end = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
            top = spacing.x4,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        item(key = "header") {
            EventHeaderCard(
                event = content.event,
                memberCount = content.stats.memberCount,
                onRenameEvent = onRenameEvent,
                onEditDate = onEditDate,
            )
        }
        if (onOpenTrace != null) {
            // PRD FR-7.7：这场是截图识别来的，就能翻回当初实际上传的行。
            item(key = "trace") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    SecondaryButton(
                        text = stringResource(R.string.trace_entry),
                        onClick = onOpenTrace,
                        leadingIcon = Icons.Outlined.List,
                    )
                }
            }
        }
        item(key = "stats") { EventDetailStatsCard(stats = content.stats) }
        if (content.pendingCount > 0) {
            item(key = "pending") { PendingBanner(pendingCount = content.pendingCount) }
        }
        item(key = "empty-attackers") {
            EmptyAttackersSection(emptyAttackers = content.emptyAttackers)
        }
        item(key = "members") {
            EventMemberTable(
                rows = content.rows,
                onOpenMemberActions = onOpenMemberActions,
                onEditAttack = onEditAttack,
            )
        }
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
    }
}

/** 加载 / 空态容器：内容区居中，边距与正文一致（320dp 不溢出）。 */
@Composable
private fun EventDetailStateContainer(
    contentPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    val spacing = LocalSpacing.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(
                horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                vertical = spacing.x6,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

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
