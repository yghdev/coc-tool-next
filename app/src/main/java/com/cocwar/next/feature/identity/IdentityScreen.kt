package com.cocwar.next.feature.identity

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.PaddingValues
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import androidx.compose.ui.unit.Dp
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 成员身份管理页（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 四个 tab：待确认 / 合并建议 / 操作记录 / 全部成员。
 * 危险操作（改名、合并）由 ViewModel 先自动备份再写库；本文件只负责展示与交互。
 *
 * @param onNavigateBack 返回上一页
 */
@Composable
fun IdentityScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IdentityViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is IdentityUiEvent.Message ->
                    snackbarHostState.showSnackbar(event.message.resolve(context))

                is IdentityUiEvent.RenameSucceeded -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.message.resolve(context),
                        actionLabel = context.getString(R.string.identity_action_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoRename(event.undo)
                    }
                }
            }
        }
    }

    IdentityContent(
        state = state,
        actions = IdentityActions(
            onNavigateBack = onNavigateBack,
            onRetry = viewModel::retry,
            onSelectTab = viewModel::selectTab,
            onTogglePendingSelection = viewModel::togglePendingSelection,
            onClearPendingSelection = viewModel::clearPendingSelection,
            onOpenPendingTargetPicker = viewModel::openPendingTargetPicker,
            onSelectPendingTarget = viewModel::selectPendingTarget,
            onMemberSearchChange = viewModel::onMemberSearchChange,
            onOpenRename = viewModel::openRenameDialog,
            onRenameInputChange = viewModel::onRenameInputChange,
            onConfirmRename = viewModel::confirmRename,
            onOpenMergeTargetPicker = viewModel::openMergeTargetPicker,
            onSelectMergeTarget = viewModel::selectMergeTarget,
            onOpenSuggestionMerge = viewModel::openSuggestionMerge,
            onChooseKeepRoster = viewModel::chooseKeepRoster,
            onConfirmMerge = viewModel::confirmMerge,
            onDismissDialog = viewModel::dismissDialog,
        ),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/**
 * 无状态内容层：便于浅/深色、空态、确认弹层的 Compose 渲染测试。
 *
 * 搜索是页面内的第二种形态（[IdentitySearchPage]）：只有「全部成员」tab 的顶栏
 * 才出现搜索图标，进入后隐藏 TabRow 与标题、顶栏换成可输入框；退出即清空关键字。
 * 不新增导航路由，app 层导航图无感知。
 */
@Composable
internal fun IdentityContent(
    state: IdentityUiState,
    actions: IdentityActions,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier,
) {
    val content = state as? IdentityUiState.Content
    var searchMode by rememberSaveable { mutableStateOf(false) }
    // 搜索只属于「全部成员」：数据未就绪或切到其它 tab 时自动退回普通形态。
    val searching = if (searchMode && content?.tab == IdentityTab.MEMBERS) content else null
    val exitSearch: () -> Unit = {
        searchMode = false
        // 退出即清空关键字，下次进入不带旧词。
        actions.onMemberSearchChange("")
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            // 搜索输入聚焦时整页顶起，避免软键盘盖住结果列表（全页只加一处）。
            .imePadding(),
        topBar = {
            if (searching != null) {
                IdentitySearchBar(
                    query = searching.memberSearch,
                    onQueryChange = actions.onMemberSearchChange,
                    onExit = exitSearch,
                )
            } else {
                AppTopBar(
                    title = stringResource(R.string.identity_title),
                    onNavigateBack = actions.onNavigateBack,
                    backContentDescription = stringResource(R.string.identity_back),
                    actions = {
                        // 只有「全部成员」有可搜内容；其它 tab 显示搜索入口会误导。
                        if (content?.tab == IdentityTab.MEMBERS) {
                            IconButton(onClick = { searchMode = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.identity_search_action),
                                )
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { contentPadding ->
        if (searching != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            ) {
                IdentitySearchPage(
                    content = searching,
                    actions = actions,
                    onExit = exitSearch,
                )
            }
        } else {
            when (state) {
                IdentityUiState.Loading -> IdentityStateContainer(contentPadding) {
                    LoadingState(message = stringResource(R.string.identity_loading))
                }

                is IdentityUiState.Failed -> IdentityStateContainer(contentPadding) {
                    ErrorState(
                        message = stringResource(R.string.identity_error_message),
                        retryLabel = stringResource(R.string.identity_retry),
                        onRetry = actions.onRetry,
                    )
                }

                is IdentityUiState.Content -> IdentityTabs(
                    content = state,
                    actions = actions,
                    contentPadding = contentPadding,
                )
            }
        }
    }

    if (state is IdentityUiState.Content) {
        IdentityDialogHost(state = state, actions = actions)
    }
}

@Composable
private fun IdentityStateContainer(
    contentPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    val spacing = LocalSpacing.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .padding(horizontal = spacing.x6, vertical = spacing.x4),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun IdentityTabs(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        val colors = LocalCocWarColors.current
        TabRow(
            selectedTabIndex = content.tab.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = colors.accent,
            divider = { SectionDivider() },
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[content.tab.ordinal]),
                    color = colors.accent,
                )
            },
        ) {
            IdentityTab.entries.forEach { tab ->
                Tab(
                    selected = tab == content.tab,
                    onClick = { actions.onSelectTab(tab) },
                    selectedContentColor = colors.accent,
                    unselectedContentColor = colors.textSecondary,
                    text = {
                        Text(
                            text = stringResource(tab.labelRes()),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                )
            }
        }
        if (content.busy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Box(modifier = Modifier.weight(1f)) {
            when (content.tab) {
                IdentityTab.PENDING -> IdentityPendingTab(content = content, actions = actions)
                IdentityTab.SUGGESTIONS -> IdentitySuggestionTab(content = content, actions = actions)
                IdentityTab.OPERATIONS -> IdentityOperationTab(content = content)
                IdentityTab.MEMBERS -> IdentityMemberTab(content = content, actions = actions)
            }
        }
    }
}

/** 页面左右边距（随屏宽变化，spec 4.1）；底部操作条与列表共用。 */
@Composable
internal fun identityHorizontalPadding(): Dp =
    pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)

/** tab 内容统一边距（页面边距随屏宽变化，spec 4.1）。 */
@Composable
internal fun identityContentPadding(): PaddingValues {
    val spacing = LocalSpacing.current
    return PaddingValues(horizontal = identityHorizontalPadding(), vertical = spacing.x3)
}

private fun IdentityTab.labelRes(): Int = when (this) {
    IdentityTab.PENDING -> R.string.identity_tab_pending
    IdentityTab.SUGGESTIONS -> R.string.identity_tab_suggestions
    IdentityTab.OPERATIONS -> R.string.identity_tab_operations
    IdentityTab.MEMBERS -> R.string.identity_tab_members
}

/** 事件文案映射：ViewModel 只产出类型，中文仍集中在 strings_identity.xml。 */
internal fun IdentityMessage.resolve(context: Context): String = when (this) {
    IdentityMessage.BackupFailed -> context.getString(R.string.identity_snackbar_backup_failed)
    is IdentityMessage.RenameDone -> context.getString(R.string.identity_snackbar_rename_done, newName)
    is IdentityMessage.RenameUndone -> context.getString(R.string.identity_snackbar_rename_undone, previousName)
    is IdentityMessage.UndoBlocked -> context.getString(R.string.identity_snackbar_undo_blocked, previousName)
    is IdentityMessage.MergeDone -> context.getString(
        R.string.identity_snackbar_merge_done,
        sourceName,
        targetName,
    )
    is IdentityMessage.PendingCorrected -> context.getString(
        R.string.identity_snackbar_pending_corrected,
        corrected,
        skipped,
    )
    is IdentityMessage.OperationFailed -> detail
        ?.takeIf { it.isNotBlank() }
        ?.let { context.getString(R.string.identity_snackbar_operation_failed, it) }
        ?: context.getString(R.string.identity_snackbar_operation_failed_generic)
}
