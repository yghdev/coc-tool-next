package com.cocwar.next.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.StoredDataSummary

/**
 * 首页：展示库内真实计数与各功能入口，不做导入/列表/统计的业务计算。
 *
 * 视觉全部走 Design System：AppTopBar / LoadingState / EmptyState /
 * PrimaryButton / SecondaryButton + Spacing Token，页面边距用 pageHorizontalPadding。
 */
@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenEventList: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRoster: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        onOpenSettings = onOpenSettings,
        onOpenEventList = onOpenEventList,
        onOpenImport = onOpenImport,
        onOpenStats = onOpenStats,
        onOpenRoster = onOpenRoster,
        modifier = modifier,
    )
}

/** 无状态内容层：便于预览与 Compose 测试，不直接依赖 ViewModel。 */
@Composable
internal fun HomeContent(
    state: HomeUiState,
    onOpenSettings: () -> Unit,
    onOpenEventList: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRoster: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.home_title),
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.nav_settings),
                        )
                    }
                },
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = spacing.x4),
        ) {
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(spacing.x5))
            // 两列等宽：PrimaryButton/SecondaryButton 默认按内容宽度，Spec 4.2 要求
            // 主要操作区对齐稳定，因此用 weight 均分（320dp 下也不溢出）。
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                PrimaryButton(
                    text = stringResource(R.string.home_action_import),
                    onClick = onOpenImport,
                    leadingIcon = Icons.Outlined.Add,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.home_action_event_list),
                    onClick = onOpenEventList,
                    leadingIcon = Icons.AutoMirrored.Outlined.List,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(spacing.x2))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SecondaryButton(
                    text = stringResource(R.string.home_action_stats),
                    onClick = onOpenStats,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
                SecondaryButton(
                    text = stringResource(R.string.home_action_roster),
                    onClick = onOpenRoster,
                    fillMaxWidth = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(modifier = Modifier.height(spacing.x6))
            when (state) {
                HomeUiState.Loading -> LoadingState(
                    message = stringResource(R.string.home_loading),
                    compact = true,
                )

                is HomeUiState.Loaded -> LoadedBlock(summary = state.summary)
            }
        }
    }
}

@Composable
private fun LoadedBlock(summary: StoredDataSummary) {
    if (summary.isEmpty) {
        EmptyState(
            title = stringResource(R.string.home_empty_title),
            description = stringResource(R.string.home_empty_description),
        )
    } else {
        StoredDataCounts(summary = summary)
    }
}

@Composable
private fun StoredDataCounts(summary: StoredDataSummary) {
    val spacing = LocalSpacing.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_counts_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(spacing.x2))
        HorizontalDivider()
        CountRow(
            label = stringResource(R.string.home_count_events),
            count = summary.warEventCount,
        )
        CountRow(
            label = stringResource(R.string.home_count_members),
            count = summary.memberCount,
        )
        CountRow(
            label = stringResource(R.string.home_count_roster),
            count = summary.rosterCount,
        )
    }
}

@Composable
private fun CountRow(label: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.End,
        )
    }
}
