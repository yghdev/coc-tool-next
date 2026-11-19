package com.cocwar.next.feature.dataoverview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 数据概览（设置 → 数据与安全）：展示库内三个真实计数。
 *
 * v3.3 由原「首页」迁入：首页取消后冷启动落在战报，库内计数不再是首屏内容。
 *
 * @param onNavigateBack 返回设置页；作为二级页必须传非空。
 */
@Composable
fun DataOverviewScreen(
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: DataOverviewViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    DataOverviewContent(state = state, onNavigateBack = onNavigateBack, modifier = modifier)
}

/** 无状态内容层：便于预览与 Compose 测试，不直接依赖 ViewModel。 */
@Composable
internal fun DataOverviewContent(
    state: DataOverviewUiState,
    onNavigateBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.data_overview_title),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        when (state) {
            DataOverviewUiState.Loading -> LoadingState(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                message = stringResource(R.string.home_loading),
            )
            is DataOverviewUiState.Loaded -> Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(
                        horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                        vertical = spacing.x4,
                    ),
                // 空库时把空态居中（与战报/统计/成员三页一致），有数据时才从顶部排列。
                verticalArrangement = if (state.summary.isEmpty) Arrangement.Center else Arrangement.spacedBy(spacing.x3),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (state.summary.isEmpty) {
                    EmptyState(
                        title = stringResource(R.string.home_empty_title),
                        description = stringResource(R.string.home_empty_description),
                    )
                } else {
                    SectionCard(title = stringResource(R.string.home_counts_title)) {
                        CountRow(
                            label = stringResource(R.string.home_count_events),
                            value = state.summary.warEventCount,
                        )
                        SectionDivider()
                        CountRow(
                            label = stringResource(R.string.home_count_members),
                            value = state.summary.memberCount,
                        )
                        SectionDivider()
                        CountRow(
                            label = stringResource(R.string.home_count_roster),
                            value = state.summary.rosterCount,
                        )
                    }
                }
            }
        }
    }
}

/** 一行「标签 + 等宽数字」；数字走等宽风格保证不同位数对齐。 */
@Composable
private fun CountRow(label: String, value: Int) {
    val colors = LocalCocWarColors.current
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = spacing.x2),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
        )
    }
}
