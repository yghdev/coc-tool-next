package com.cocwar.next.feature.roster

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.Role

/**
 * 成员详情页（PRD FR-6.5 / UI-DESIGN-SPEC §7.5）：花名册列表点行的二级页。
 *
 * 结构（spec §7.5 的六段）：基本信息 → 月度表现（可前后翻月）→ 逐场记录 + 每次进攻
 * → 成员管理（改职位 / 移出）。不是「几个大数字的仪表盘」：逐场记录是页面主体。
 *
 * @param memberId 花名册行的 memberId（由导航参数注入）
 * @param onNavigateBack 返回花名册列表
 */
@Composable
fun MemberDetailScreen(
    memberId: Long,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MemberDetailViewModel = hiltViewModel(),
) {
    LaunchedEffect(memberId) { viewModel.load(memberId) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    MemberDetailContent(
        state = state,
        actions = MemberDetailActions(
            onNavigateBack = onNavigateBack,
            onPreviousMonth = viewModel::onPreviousMonth,
            onNextMonth = viewModel::onNextMonth,
            onOpenRolePicker = viewModel::onOpenRolePicker,
            onDismissRolePicker = viewModel::onDismissRolePicker,
            onSelectRole = viewModel::onSelectRole,
            onRequestRemove = viewModel::onRequestRemove,
            onDismissRemove = viewModel::onDismissRemove,
            onConfirmRemove = viewModel::onConfirmRemove,
            onUndoRemove = viewModel::onUndoRemove,
            onDismissSnackbar = viewModel::dismissSnackbar,
            onRetry = { viewModel.load(memberId) },
        ),
        modifier = modifier,
    )
}

/** 页面全部交互回调；内容层无状态，便于 Compose 测试。 */
internal data class MemberDetailActions(
    val onNavigateBack: () -> Unit = {},
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
    val onOpenRolePicker: () -> Unit = {},
    val onDismissRolePicker: () -> Unit = {},
    val onSelectRole: (Role) -> Unit = {},
    val onRequestRemove: () -> Unit = {},
    val onDismissRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onUndoRemove: () -> Unit = {},
    val onDismissSnackbar: () -> Unit = {},
    /** 读取失败时的重试（UI-DESIGN-SPEC §9：错误必须可恢复）。 */
    val onRetry: () -> Unit = {},
)

/** 无状态内容层：Loading / Failed / Content + 两个弹层 + 撤销 Snackbar。 */
@Composable
internal fun MemberDetailContent(
    state: MemberDetailUiState,
    actions: MemberDetailActions,
    modifier: Modifier = Modifier,
) {
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    val spacing = LocalSpacing.current
    val content = state as? MemberDetailUiState.Content

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.member_detail_title),
                onNavigateBack = actions.onNavigateBack,
                backContentDescription = stringResource(R.string.roster_back),
            )
        },
        snackbarHost = {
            content?.snackbar?.let { snackbar ->
                MemberDetailSnackbarHost(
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
            when (state) {
                MemberDetailUiState.Loading -> LoadingState(
                    message = stringResource(R.string.roster_detail_loading),
                    modifier = Modifier.align(Alignment.Center),
                )

                MemberDetailUiState.Failed -> ErrorState(
                    title = stringResource(R.string.roster_failed_title),
                    message = stringResource(R.string.roster_detail_failed),
                    onRetry = actions.onRetry,
                    modifier = Modifier.align(Alignment.Center),
                )

                is MemberDetailUiState.Content -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = horizontalPadding, vertical = spacing.x3),
                    verticalArrangement = Arrangement.spacedBy(spacing.x3),
                ) {
                    MemberDetailHeader(state = state)
                    MemberBasicCard(state = state)
                    MemberMonthCard(
                        state = state,
                        onPreviousMonth = actions.onPreviousMonth,
                        onNextMonth = actions.onNextMonth,
                    )
                    MemberRecordsCard(state = state)
                    MemberManageCard(
                        state = state,
                        onOpenRolePicker = actions.onOpenRolePicker,
                        onRequestRemove = actions.onRequestRemove,
                    )
                }
            }
        }
    }

    content?.rolePicker?.let { picker ->
        RosterRolePickerDialog(
            state = picker,
            onSelectRole = actions.onSelectRole,
            onDismiss = actions.onDismissRolePicker,
        )
    }
    content?.removeConfirm?.let { confirm ->
        RosterRemoveConfirmDialog(
            state = confirm,
            onConfirm = actions.onConfirmRemove,
            onDismiss = actions.onDismissRemove,
        )
    }
}

/** 移出成功带「撤销」（FR-6.4 的 5 秒窗口），其余为一次性提示。 */
@Composable
private fun MemberDetailSnackbarHost(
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
            text = memberSnackbarText(snackbar),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Start,
        )
    }
}

@Composable
private fun memberSnackbarText(snackbar: RosterSnackbar): String = when (snackbar) {
    is RosterSnackbar.Added -> stringResource(R.string.roster_add_result, snackbar.addedCount)
    is RosterSnackbar.Removed -> stringResource(R.string.roster_removed_snackbar, snackbar.memberName)
    is RosterSnackbar.Restored -> stringResource(R.string.roster_restored_snackbar, snackbar.memberName)
    RosterSnackbar.RestoreOrderAdjusted -> stringResource(R.string.roster_restore_adjusted_snackbar)
    RosterSnackbar.ActionFailed -> stringResource(R.string.roster_action_failed)
}
