package com.cocwar.next.feature.eventlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ActiveFilterRow
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.AppTopBarAction
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.MonthPickerDialog
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.domain.capture.ScreenshotToolItem
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.scope.MonthWindow
import kotlinx.coroutines.delay

/**
 * 战报列表页（PRD FR-2.1 / FR-2.2 / FR-2.3 的列表侧）。
 *
 * @param onNavigateBack 返回上一页。
 * @param onOpenImport 进入导入页（空态引导与顶栏入口）。
 *
 * 设置入口不放在本页顶栏：底部导航「设置」已经是唯一入口（2026-11-08 决定；v2.4 由「更多」改名）。
 * @param onOpenDetail 打开某场战报详情，入参是 `WarEvent.id`。
 * @param onOpenSeason 打开某年某月的联赛赛季视图（PRD FR-5.1：从列表联赛组头进入）。
 * @param onOpenCapture 顶栏「去截屏」缺权限时进「截图工具」页，参数=要高亮的区块（PRD FR-11.6）。
 */
@Composable
fun EventListScreen(
    onNavigateBack: (() -> Unit)? = null,
    onOpenImport: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenSeason: (year: Int, month: Int) -> Unit = { _, _ -> },
    onOpenCapture: (ScreenshotToolItem?) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: EventListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    EventListContent(
        state = state,
        actions = EventListActions(
            onNavigateBack = onNavigateBack,
            onOpenImport = onOpenImport,
            onOpenDetail = onOpenDetail,
            onOpenSeason = onOpenSeason,
            onSelectType = viewModel::selectType,
            onSelectMonth = viewModel::selectMonth,
            onRequestDelete = viewModel::requestDelete,
            onDismissDelete = viewModel::dismissDelete,
            onConfirmDelete = viewModel::confirmDelete,
            onUndoDelete = viewModel::undoDelete,
            onRetry = viewModel::retry,
        ),
        capture = rememberCaptureEntry(onOpenTools = onOpenCapture),
        modifier = modifier,
    )
}

/** 列表页的全部交互回调；内容层保持无状态，便于 Compose 渲染测试。 */
internal data class EventListActions(
    val onNavigateBack: (() -> Unit)? = null,
    val onOpenImport: () -> Unit = {},
    val onOpenDetail: (String) -> Unit = {},
    val onOpenSeason: (year: Int, month: Int) -> Unit = { _, _ -> },
    val onSelectType: (WarType) -> Unit = {},
    val onSelectMonth: (Int, Int) -> Unit = { _, _ -> },
    val onRequestDelete: (EventListItem) -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onConfirmDelete: () -> Unit = {},
    val onUndoDelete: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * 无状态内容层：所有业务状态来自 [state]，所有动作走 [actions]。
 *
 * 空态矩阵（PRD FR-2.2 / FR-4.5）在这里分流，任何分支都不会出现「加载失败」。
 */
@Composable
internal fun EventListContent(
    state: EventListUiState,
    actions: EventListActions,
    capture: CaptureEntry = CaptureEntry(
        onClick = {},
        message = null,
        onMessageDismissed = {},
    ),
    modifier: Modifier = Modifier,
) {
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.eventlist_title),
                onNavigateBack = actions.onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
                actions = {
                    // 筛选收进弹层：顶栏只留一个入口，页面不再被筛选条占掉一条首屏高度。
                    AppTopBarAction(
                        painter = painterResource(R.drawable.ic_filter_list),
                        contentDescription = stringResource(R.string.filter_open_description),
                        onClick = { showFilterSheet = true },
                    )
                    // v2.4：顶栏第二入口从「导入」改为「去截屏」（导入已有底栏中心动作）。
                    // FR-11.6：点击先做权限体检，缺项进工具页高亮、齐备直接起悬浮球 + 游戏。
                    AppTopBarAction(
                        painter = painterResource(R.drawable.ic_topbar_capture),
                        contentDescription = stringResource(R.string.eventlist_capture_description),
                        onClick = capture.onClick,
                    )
                },
            )
        },
        snackbarHost = {
            // 删除结果优先：它是刚触发的、带撤销的强反馈；截屏启动提示随后补位。
            val deletion = state.userMessage
            if (deletion != null) {
                EventListSnackbar(message = deletion, onUndo = actions.onUndoDelete)
            } else if (capture.message != null) {
                CaptureEntrySnackbar(
                    message = capture.message,
                    onDismiss = capture.onMessageDismissed,
                )
            }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            if (!isDefaultFilter(state.filter)) {
                val typeLabel = stringResource(
                    if (state.filter.type == WarType.WAR) {
                        R.string.eventlist_type_war
                    } else {
                        R.string.eventlist_type_league
                    },
                )
                ActiveFilterRow(
                    text = stringResource(
                        R.string.filter_summary,
                        typeLabel,
                        DateTimeFormat.formatMonth(state.filter.year, state.filter.month),
                    ),
                    openContentDescription = stringResource(R.string.filter_open_description),
                    clearLabel = stringResource(R.string.filter_clear),
                    onOpen = { showFilterSheet = true },
                    onClear = { restoreDefaultFilter(actions) },
                )
            }
            EventListSeasonRow(
                year = state.filter.year,
                month = state.filter.month,
                recordedCount = state.monthLeagueCount,
                onOpen = actions.onOpenSeason,
            )
            Box(modifier = Modifier.weight(1f)) {
                when {
                    state.isLoading -> EventListLoading()
                    state.errorMessage != null -> EventListErrorState(
                        message = state.errorMessage.orEmpty(),
                        onRetry = actions.onRetry,
                    )
                    state.emptyState != null -> EventListEmptyStateView(
                        emptyState = state.emptyState,
                        onImport = actions.onOpenImport,
                        onSwitchMonth = { showMonthPicker = true },
                        onSwitchType = { actions.onSelectType(otherType(state.filter.type)) },
                    )
                    else -> EventListRows(
                        items = state.items,
                        leagueGroup = state.leagueGroup,
                        onOpenDetail = actions.onOpenDetail,
                        onRequestDelete = actions.onRequestDelete,
                        onOpenSeason = actions.onOpenSeason,
                    )
                }
            }
        }
    }

    if (showFilterSheet) {
        EventListFilterSheet(
            filter = state.filter,
            onSelectType = actions.onSelectType,
            onOpenMonthPicker = { showMonthPicker = true },
            onReset = { restoreDefaultFilter(actions) },
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showMonthPicker) {
        val resources = LocalContext.current.resources
        MonthPickerDialog(
            initialYear = state.filter.year,
            initialMonth = state.filter.month,
            onMonthSelected = { year, month ->
                actions.onSelectMonth(year, month)
                showMonthPicker = false
            },
            onDismissRequest = { showMonthPicker = false },
            title = stringResource(R.string.eventlist_month_picker_title),
            closeLabel = stringResource(R.string.eventlist_month_picker_close),
            previousYearContentDescription = stringResource(R.string.eventlist_month_picker_previous_year),
            nextYearContentDescription = stringResource(R.string.eventlist_month_picker_next_year),
            yearLabel = { year -> resources.getString(R.string.eventlist_month_picker_year, year) },
            monthLabel = { month -> resources.getString(R.string.eventlist_month_picker_month, month) },
        )
    }

    state.pendingDelete?.let { item ->
        EventListDeleteDialog(
            item = item,
            onConfirm = actions.onConfirmDelete,
            onDismiss = actions.onDismissDelete,
        )
    }
}

/** 删除前确认（PRD FR-2.3 / 10.4）：确认后才取快照并删库，按钮语气走危险色。 */
@Composable
private fun EventListDeleteDialog(
    item: EventListItem,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.eventlist_delete_dialog_title),
        message = stringResource(
            R.string.eventlist_delete_dialog_message,
            WarNameFormatter.displayName(item.event.name),
        ),
        confirmLabel = stringResource(R.string.eventlist_delete_confirm),
        dismissLabel = stringResource(R.string.eventlist_cancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true,
    )
}

/** 状态驱动的 Snackbar：删除成功带「撤销」；失败只提示，4 秒后由 ViewModel 清除。 */
@Composable
private fun EventListSnackbar(
    message: EventListUserMessage,
    onUndo: () -> Unit,
) {
    val action: (@Composable () -> Unit)? = if (message is EventListUserMessage.Deleted) {
        {
            TextButton(onClick = onUndo) {
                Text(text = stringResource(R.string.eventlist_undo))
            }
        }
    } else {
        null
    }
    Snackbar(
        action = action,
        modifier = Modifier.padding(LocalSpacing.current.x4),
    ) {
        Text(text = userMessageText(message))
    }
}

/**
 * 「去截屏」启动失败提示（PRD FR-11.6）：要说清是「悬浮球没起来」还是「游戏没启动」，
 * 否则用户只会看到一次无信息的启动。
 *
 * 4 秒后自动消失，与删除提示的时长保持一致。
 */
@Composable
private fun CaptureEntrySnackbar(
    message: CaptureEntryMessage,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(message) {
        delay(CAPTURE_SNACKBAR_MILLIS)
        onDismiss()
    }
    Snackbar(modifier = Modifier.padding(LocalSpacing.current.x4)) {
        Text(text = captureEntryMessageText(message))
    }
}

@Composable
private fun captureEntryMessageText(message: CaptureEntryMessage): String = when (message) {
    CaptureEntryMessage.BALL_FAILED -> stringResource(R.string.capture_entry_ball_failed)
    CaptureEntryMessage.GAME_FAILED -> stringResource(R.string.capture_entry_game_failed)
    CaptureEntryMessage.ACCESSIBILITY_CONNECTING -> stringResource(R.string.capture_entry_accessibility_connecting)
}

/** 启动失败提示的停留时长（毫秒）。 */
private const val CAPTURE_SNACKBAR_MILLIS = 4_000L

@Composable
private fun userMessageText(message: EventListUserMessage): String = when (message) {
    is EventListUserMessage.Deleted ->
        stringResource(R.string.eventlist_deleted_message, message.eventName)
    EventListUserMessage.DeleteFailed -> stringResource(R.string.eventlist_delete_failed)
    EventListUserMessage.RestoreFailed -> stringResource(R.string.eventlist_restore_failed)
}

/**
 * 默认筛选：部落战 + 当前东八区自然月（PRD 6.10）。
 *
 * 只有偏离默认值时才在页面上显示一行摘要，默认状态不占任何高度。
 */
internal fun isDefaultFilter(filter: EventListFilter): Boolean {
    val now = MonthWindow.yearMonthOf(System.currentTimeMillis())
    return filter.type == WarType.WAR && filter.year == now.year && filter.month == now.month
}

/** 重置回默认筛选（弹层「重置」与摘要行「清除」共用）。 */
private fun restoreDefaultFilter(actions: EventListActions) {
    val now = MonthWindow.yearMonthOf(System.currentTimeMillis())
    actions.onSelectType(WarType.WAR)
    actions.onSelectMonth(now.year, now.month)
}

/** 另一类型：空态里的「切换到部落战 / 联赛」。 */
internal fun otherType(type: WarType): WarType = when (type) {
    WarType.WAR -> WarType.LEAGUE
    WarType.LEAGUE -> WarType.WAR
}