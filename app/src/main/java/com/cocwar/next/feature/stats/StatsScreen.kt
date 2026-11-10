package com.cocwar.next.feature.stats

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.ActiveFilterRow
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.MonthPickerDialog
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.format.DateTimeFormat
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.MonthWindow

/**
 * 统计页（PRD FR-4.1 ~ FR-4.6）。
 *
 * 导航由 `app/` 层注入（Lead 集成 StatsRoute），本文件不创建路由；
 * 统计口径全部来自 [StatsViewModel] 暴露的 `MonthlyStatsData`（domain 纯计算）。
 *
 * @param onNavigateBack 返回上一页。
 * @param onOpenEventDetail 打开某场战报详情（总览逐场卡片）。
 * @param onOpenPendingCorrection 打开待确认身份的纠正入口（传入首个 pending 事件 id）。
 * @param onOpenImport 空态「去导入」引导。
 */
@Composable
fun StatsScreen(
    onNavigateBack: () -> Unit,
    onOpenEventDetail: (String) -> Unit,
    onOpenPendingCorrection: (String) -> Unit,
    onOpenImport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 分享按钮是否可用直接由状态推导：有数据才可点（不再依赖热流是否已被订阅）。
    val shareEnabled = (state as? StatsUiState.Content)
        ?.data
        ?.overview
        ?.eventCount
        ?.let { it > 0 } == true
    val snackbarHostState = remember { SnackbarHostState() }
    var shareFailed by remember { mutableStateOf(false) }
    val shareFailedMessage = stringResource(R.string.stats_share_failed)
    LaunchedEffect(shareFailed) {
        if (shareFailed) {
            snackbarHostState.showSnackbar(shareFailedMessage)
            shareFailed = false
        }
    }
    StatsContent(
        state = state,
        shareEnabled = shareEnabled,
        snackbarHostState = snackbarHostState,
        actions = StatsActions(
            onNavigateBack = onNavigateBack,
            onOpenEventDetail = onOpenEventDetail,
            onOpenPendingCorrection = onOpenPendingCorrection,
            onOpenImport = onOpenImport,
            onSelectType = viewModel::selectType,
            onSelectMonth = viewModel::selectMonth,
            onSelectTab = viewModel::selectTab,
            onRetry = viewModel::retry,
            onShareReport = {
                scope.launch {
                    val csv = viewModel.buildMonthlyReport()
                    if (csv == null) return@launch
                    val sent = sendReport(
                        context = context,
                        report = csv,
                        chooserTitle = context.getString(R.string.stats_share_chooser_title),
                        subject = context.getString(R.string.stats_share_subject),
                    )
                    if (!sent) shareFailed = true
                }
            },
        ),
        modifier = modifier,
    )
}

/** 统计页全部交互回调；内容层保持无状态，便于 Compose 测试。 */
internal data class StatsActions(
    val onNavigateBack: () -> Unit = {},
    val onOpenEventDetail: (String) -> Unit = {},
    val onOpenPendingCorrection: (String) -> Unit = {},
    val onOpenImport: () -> Unit = {},
    val onSelectType: (WarType) -> Unit = {},
    val onSelectMonth: (Int, Int) -> Unit = { _, _ -> },
    val onSelectTab: (StatsTab) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onShareReport: () -> Unit = {},
)

/** 无状态内容层：Loading / Failure / Content 三种状态，空态由 [StatsEmptyStateView] 统一呈现。 */
@Composable
internal fun StatsContent(
    state: StatsUiState,
    actions: StatsActions,
    modifier: Modifier = Modifier,
    shareEnabled: Boolean = false,
    snackbarHostState: SnackbarHostState? = null,
) {
    var showMonthPicker by rememberSaveable { mutableStateOf(false) }
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }
    val selectedTab = (state as? StatsUiState.Content)?.selectedTab ?: StatsTab.OVERVIEW

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.stats_title),
                onNavigateBack = actions.onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
                actions = {
                    // 筛选收进弹层（类型 + 月份），页面只保留三视图切换。
                    IconButton(onClick = { showFilterSheet = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_filter_list),
                            contentDescription = stringResource(R.string.filter_open_description),
                        )
                    }
                    IconButton(
                        onClick = actions.onShareReport,
                        enabled = shareEnabled,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.stats_share_report),
                        )
                    }
                },
            )
        },
        snackbarHost = {
            snackbarHostState?.let { hostState -> SnackbarHost(hostState = hostState) }
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            StatsViewSwitcher(
                selectedTab = selectedTab,
                onSelectTab = actions.onSelectTab,
            )
            if (!isDefaultFilter(state.filter)) {
                val typeLabel = stringResource(
                    if (state.filter.type == WarType.WAR) {
                        R.string.stats_type_war
                    } else {
                        R.string.stats_type_league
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
            SectionDivider()
            if (state is StatsUiState.Content && state.data.pendingIdentityCount > 0) {
                StatsPendingBanner(
                    pendingCount = state.data.pendingIdentityCount,
                    onOpenPendingCorrection = {
                        state.pendingEventId?.let(actions.onOpenPendingCorrection)
                    },
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                when (state) {
                    is StatsUiState.Loading -> StatsCentered {
                        LoadingState(message = stringResource(R.string.stats_loading))
                    }

                    is StatsUiState.Failed -> StatsCentered {
                        ErrorState(
                            title = stringResource(R.string.stats_failure_title),
                            message = stringResource(R.string.stats_failure_message),
                            retryLabel = stringResource(R.string.stats_retry),
                            onRetry = actions.onRetry,
                        )
                    }

                    is StatsUiState.Content -> {
                        val emptyState = state.emptyState
                        if (emptyState != null) {
                            StatsEmptyStateView(
                                emptyState = emptyState,
                                onOpenImport = actions.onOpenImport,
                                onSwitchMonth = { showMonthPicker = true },
                                onSwitchType = actions.onSelectType,
                            )
                        } else {
                            when (state.selectedTab) {
                                StatsTab.OVERVIEW -> StatsOverviewView(
                                    data = state.data.overview,
                                    onOpenEventDetail = actions.onOpenEventDetail,
                                )

                                StatsTab.MEMBERS -> StatsMembersView(
                                    data = state.data.memberData,
                                    eventCount = state.data.overview.eventCount,
                                )

                                StatsTab.ALERTS -> StatsAlertsView(alerts = state.data.alerts)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        StatsFilterSheet(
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
            title = stringResource(R.string.stats_month_picker_title),
            closeLabel = stringResource(R.string.stats_month_picker_close),
            previousYearContentDescription = stringResource(R.string.stats_month_picker_previous_year),
            nextYearContentDescription = stringResource(R.string.stats_month_picker_next_year),
            yearLabel = { year -> resources.getString(R.string.stats_month_picker_year, year) },
            monthLabel = { month -> resources.getString(R.string.stats_month_picker_month, month) },
        )
    }
}

/** 加载/失败态在内容区居中，保持页面边距与 320dp 小屏不溢出。 */
@Composable
private fun StatsCentered(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    val spacing = LocalSpacing.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = pageHorizontalPadding(configuration.screenWidthDp),
                vertical = spacing.x4,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** 用系统分享面板发出月度报告文本（FR-8.5）；返回是否成功唤起面板。 */
private fun sendReport(
    context: Context,
    report: String,
    chooserTitle: String,
    subject: String,
): Boolean = runCatching {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, report)
    }
    context.startActivity(Intent.createChooser(sendIntent, chooserTitle))
}.isSuccess

/**
 * 默认筛选：部落战 + 当前东八区自然月（PRD 6.10）。
 *
 * 只有偏离默认值时才在页面上显示一行摘要，默认状态不占任何高度。
 */
internal fun isDefaultFilter(filter: StatsFilter): Boolean {
    val now = MonthWindow.yearMonthOf(System.currentTimeMillis())
    return filter.type == WarType.WAR && filter.year == now.year && filter.month == now.month
}

/** 重置回默认筛选（弹层「重置」与摘要行「清除」共用）。 */
private fun restoreDefaultFilter(actions: StatsActions) {
    val now = MonthWindow.yearMonthOf(System.currentTimeMillis())
    actions.onSelectType(WarType.WAR)
    actions.onSelectMonth(now.year, now.month)
}

