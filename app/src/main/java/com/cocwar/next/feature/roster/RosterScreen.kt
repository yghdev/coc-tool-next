package com.cocwar.next.feature.roster

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import com.cocwar.next.feature.roster.cloud.CloudRosterImportUiState
import com.cocwar.next.feature.roster.cloud.CloudRosterImportViewModel

/**
 * 花名册页面（PRD FR-6.1 ~ FR-6.5 / 6.8 / 6.9）。
 *
 * 导航由 `app/` 层注入（Lead 集成 RosterRoute），本文件不创建路由；
 * 列表排序/筛选与四种写操作均由 [RosterViewModel] + domain 规划/命令仓储完成。
 */
@Composable
fun RosterScreen(
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onOpenCloudSettings: () -> Unit = {},
    viewModel: RosterViewModel = hiltViewModel(),
    cloudViewModel: CloudRosterImportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val cloudState by cloudViewModel.state.collectAsStateWithLifecycle()

    // M4 收尾：花名册截图云识别 → roster CSV → 现有批量更新四类差异预览。
    val cloudPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_CLOUD_IMAGES),
    ) { uris ->
        if (uris.isNotEmpty()) cloudViewModel.onImagesSelected(uris)
    }
    LaunchedEffect(cloudViewModel) {
        cloudViewModel.csv.collect { csv ->
            viewModel.onBatchTextChange(csv)
            viewModel.previewBatch()
        }
    }

    RosterContent(
        state = state,
        cloudState = cloudState,
        actions = RosterActions(
            onNavigateBack = onNavigateBack,
            onRetry = viewModel::retry,
            onFilterChange = viewModel::onFilterChange,
            onOpenAdd = viewModel::openAddDialog,
            onDismissAdd = viewModel::dismissAddDialog,
            onAddTextChange = viewModel::onAddTextChange,
            onConfirmAdd = viewModel::confirmAdd,
            onOpenRolePicker = viewModel::openRolePicker,
            onDismissRolePicker = viewModel::dismissRolePicker,
            onSelectRole = viewModel::selectRole,
            onRequestRemove = viewModel::requestRemove,
            onDismissRemove = viewModel::dismissRemoveConfirm,
            onConfirmRemove = viewModel::confirmRemove,
            onUndoRemove = viewModel::undoRemove,
            onOpenMemberDetail = viewModel::openMemberDetail,
            onDismissMemberDetail = viewModel::dismissMemberDetail,
            onOpenBatchUpdate = viewModel::openBatchUpdate,
            onDismissBatchUpdate = viewModel::dismissBatchUpdate,
            onBatchTextChange = viewModel::onBatchTextChange,
            onPreviewBatch = viewModel::previewBatch,
            onApplyBatch = viewModel::applyBatch,
            onCloudPickScreenshots = {
                cloudPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onCloudPrivacyConfirm = cloudViewModel::onPrivacyConfirmed,
            onCloudPrivacyCancel = cloudViewModel::onPrivacyCancelled,
            onCloudErrorDismiss = cloudViewModel::onErrorDismissed,
            onOpenCloudSettings = onOpenCloudSettings,
            onRequestRemoveFromDetail = viewModel::requestRemoveById,
        ),
        modifier = modifier,
    )
}

/** 花名册页全部交互回调；内容层无状态，便于 Compose 测试。 */
internal data class RosterActions(
    val onNavigateBack: (() -> Unit)? = null,
    val onRetry: () -> Unit = {},
    val onFilterChange: (String) -> Unit = {},
    val onOpenAdd: () -> Unit = {},
    val onDismissAdd: () -> Unit = {},
    val onAddTextChange: (String) -> Unit = {},
    val onConfirmAdd: () -> Unit = {},
    val onOpenRolePicker: (RosterMember) -> Unit = {},
    val onDismissRolePicker: () -> Unit = {},
    val onSelectRole: (Role) -> Unit = {},
    val onRequestRemove: (RosterMember) -> Unit = {},
    val onDismissRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onUndoRemove: () -> Unit = {},
    val onOpenMemberDetail: (RosterMember) -> Unit = {},
    val onDismissMemberDetail: () -> Unit = {},
    val onOpenBatchUpdate: () -> Unit = {},
    val onDismissBatchUpdate: () -> Unit = {},
    val onBatchTextChange: (String) -> Unit = {},
    val onPreviewBatch: () -> Unit = {},
    val onApplyBatch: () -> Unit = {},
    val onCloudPickScreenshots: () -> Unit = {},
    val onCloudPrivacyConfirm: () -> Unit = {},
    val onCloudPrivacyCancel: () -> Unit = {},
    val onCloudErrorDismiss: () -> Unit = {},
    val onOpenCloudSettings: () -> Unit = {},
    /** 成员详情弹层里的可见移出入口（左滑之外的替代路径）。 */
    val onRequestRemoveFromDetail: (Long, String, Role) -> Unit = { _, _, _ -> },
)

/**
 * 无状态内容层：Loading / Failed / Content，弹层由 Content 派生状态驱动。
 *
 * 搜索是页面内的第二种形态（[RosterSearchPage]）：顶栏搜索图标进入，关闭图标 /
 * 系统返回键退出并清空关键字——不新增导航路由（app 层导航图无感知）。
 */
@Composable
internal fun RosterContent(
    state: RosterUiState,
    actions: RosterActions,
    modifier: Modifier = Modifier,
    cloudState: CloudRosterImportUiState = CloudRosterImportUiState.Idle,
) {
    val content = state as? RosterUiState.Content
    var searchMode by rememberSaveable { mutableStateOf(false) }
    // 列表尚未加载完成时不允许停留在搜索形态（此时顶栏搜索图标也点不到）。
    val searchActive = searchMode && content != null
    val exitSearch: () -> Unit = {
        searchMode = false
        // 退出即清空关键字，下次进入不带旧词（FR-6.1）。
        actions.onFilterChange("")
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            // 搜索页输入框聚焦时整页顶起，避免软键盘盖住结果列表（P1-1 全页只加一处）。
            .imePadding(),
        topBar = {
            if (searchActive) {
                RosterSearchBar(
                    query = content?.filterQuery.orEmpty(),
                    onQueryChange = actions.onFilterChange,
                    onExit = exitSearch,
                )
            } else {
                AppTopBar(
                    title = stringResource(R.string.roster_title),
                    onNavigateBack = actions.onNavigateBack,
                    backContentDescription = stringResource(R.string.roster_back),
                    actions = {
                        // 顺序：搜索（最靠标题）→ 批量更新 → 新增。
                        IconButton(
                            onClick = { searchMode = true },
                            enabled = content?.roster?.isNotEmpty() == true,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.roster_search_action),
                            )
                        }
                        IconButton(onClick = actions.onOpenBatchUpdate) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.roster_batch_title),
                            )
                        }
                        IconButton(onClick = actions.onOpenAdd) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.roster_add),
                            )
                        }
                    },
                )
            }
        },
        snackbarHost = {
            content?.snackbar?.let { snackbar ->
                RosterSnackbarHost(
                    snackbar = snackbar,
                    onUndo = actions.onUndoRemove,
                )
            }
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            if (searchActive) {
                RosterSearchPage(
                    rosterCount = content?.roster?.size ?: 0,
                    members = content?.visible.orEmpty(),
                    onQueryChange = actions.onFilterChange,
                    onExit = exitSearch,
                    onOpenDetail = actions.onOpenMemberDetail,
                    onOpenRolePicker = actions.onOpenRolePicker,
                    onRequestRemove = actions.onRequestRemove,
                )
            } else {
                when (state) {
                    RosterUiState.Loading -> RosterCentered {
                        LoadingState(message = stringResource(R.string.roster_detail_loading))
                    }

                    RosterUiState.Failed -> RosterCentered {
                        ErrorState(
                            title = stringResource(R.string.roster_failed_title),
                            message = stringResource(R.string.roster_failed_message),
                            retryLabel = stringResource(R.string.roster_retry),
                            onRetry = actions.onRetry,
                        )
                    }

                    // 常驻搜索框已移除：搜索是顶栏入口 + 独立搜索形态（见 RosterSearchPage）。
                    is RosterUiState.Content -> Column(modifier = Modifier.fillMaxSize()) {
                        SectionDivider()
                        when {
                            state.roster.isEmpty() -> RosterEmptyState(
                                title = stringResource(R.string.roster_empty_title),
                                description = stringResource(R.string.roster_empty_description),
                                actionLabel = stringResource(R.string.roster_add),
                                onAction = actions.onOpenAdd,
                                icon = Icons.Outlined.Person,
                            )

                            state.visible.isEmpty() -> RosterFilterEmptyState(
                                onClear = { actions.onFilterChange("") },
                            )

                            else -> RosterGroupedList(
                                rosterCount = state.roster.size,
                                members = state.visible,
                                onOpenDetail = actions.onOpenMemberDetail,
                                onOpenRolePicker = actions.onOpenRolePicker,
                                onRequestRemove = actions.onRequestRemove,
                            )
                        }
                    }
                }
            }
        }
    }

    content?.let { loaded ->
        RosterDialogHost(content = loaded, actions = actions, cloudState = cloudState)
    }
}

/** 中性空态：花名册为空 / 筛选无结果（两者文案不同，见 PRD FR-6.1）。 */
@Composable
private fun RosterEmptyState(
    title: String,
    description: String,
    actionLabel: String,
    onAction: () -> Unit,
    icon: ImageVector,
) {
    RosterCentered {
        EmptyState(
            title = title,
            description = description,
            icon = icon,
            actionLabel = actionLabel,
            onAction = onAction,
        )
    }
}

/** 搜索/筛选无结果空态：清空关键字回到全量列表（FR-6.1）。 */
@Composable
internal fun RosterFilterEmptyState(onClear: () -> Unit) {
    RosterEmptyState(
        title = stringResource(R.string.roster_filter_empty_title),
        description = stringResource(R.string.roster_filter_empty_description),
        actionLabel = stringResource(R.string.roster_filter_clear),
        onAction = onClear,
        icon = Icons.Outlined.Search,
    )
}

@Composable
private fun RosterCentered(content: @Composable () -> Unit) {
    val configuration = LocalConfiguration.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = pageHorizontalPadding(configuration.screenWidthDp)),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/** Snackbar：移出成功带「撤销」；其余为一次性提示。 */
@Composable
private fun RosterSnackbarHost(
    snackbar: RosterSnackbar,
    onUndo: () -> Unit,
) {
    val action: (@Composable () -> Unit)? = if (snackbar is RosterSnackbar.Removed) {
        {
            TextButton(onClick = onUndo) {
                Text(text = stringResource(R.string.roster_undo))
            }
        }
    } else {
        null
    }
    Snackbar(
        action = action,
        modifier = Modifier.padding(LocalSpacing.current.x4),
    ) {
        Text(
            text = rosterSnackbarText(snackbar),
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun rosterSnackbarText(snackbar: RosterSnackbar): String = when (snackbar) {
    is RosterSnackbar.Added -> stringResource(R.string.roster_add_result, snackbar.addedCount)
    is RosterSnackbar.Removed -> stringResource(R.string.roster_removed_snackbar, snackbar.memberName)
    is RosterSnackbar.Restored -> stringResource(R.string.roster_restored_snackbar, snackbar.memberName)
    RosterSnackbar.RestoreOrderAdjusted -> stringResource(R.string.roster_restore_adjusted_snackbar)
    RosterSnackbar.ActionFailed -> stringResource(R.string.roster_action_failed)
}
