package com.cocwar.next.feature.season

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.rule.stats.SeasonStatsData

/**
 * 联赛赛季页（PRD FR-5.1 ~ FR-5.4）。
 *
 * 范围 = 某年某月的全部联赛场次（1~7 场，可能不足 7 场）；归档月份由调用方传入，
 * 页面不做任何「赛季窗口 / 开始日」推算，也不补空场次。
 *
 * v2.0 版面：Hero 白卡（唯一视觉焦点）→ 「场次总览」区块标题 + 白卡 + 无卡行 + 1px 分隔线
 * → 「成员出战轮换」同上。卡片最多一层，空/加载/错误三态复用公共组件。
 *
 * 本页只消费 [SeasonStatsData]；导航由 `app/` 层注入，本文件不创建路由。
 *
 * @param year 目标年份
 * @param month 目标月份（1..12）
 * @param onNavigateBack 返回上一页
 * @param onOpenEventDetail 打开某一场联赛详情（传 eventId）
 */
@Composable
fun SeasonScreen(
    year: Int,
    month: Int,
    onNavigateBack: () -> Unit,
    onOpenEventDetail: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeasonViewModel = hiltViewModel(),
) {
    LaunchedEffect(year, month) { viewModel.load(year, month) }

    val state by viewModel.state.collectAsStateWithLifecycle()
    SeasonContent(
        state = state,
        year = year,
        month = month,
        onNavigateBack = onNavigateBack,
        onOpenEventDetail = onOpenEventDetail,
        onRetry = viewModel::retry,
        modifier = modifier,
    )
}

/** 无状态内容层：便于 Compose 渲染测试（浅/深/空态）与后续预览。 */
@Composable
internal fun SeasonContent(
    state: SeasonUiState,
    year: Int,
    month: Int,
    onNavigateBack: () -> Unit,
    onOpenEventDetail: (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.season_title, year, month),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.season_back),
            )
        },
    ) { contentPadding ->
        when (state) {
            SeasonUiState.Loading -> SeasonStateContainer(contentPadding) {
                LoadingState(message = stringResource(R.string.season_loading))
            }

            SeasonUiState.Empty -> SeasonStateContainer(contentPadding) {
                EmptyState(
                    title = stringResource(R.string.season_empty_title),
                    description = stringResource(R.string.season_empty_description),
                )
            }

            SeasonUiState.Failure -> SeasonStateContainer(contentPadding) {
                ErrorState(
                    message = stringResource(R.string.season_error_message),
                    retryLabel = stringResource(R.string.season_retry),
                    onRetry = onRetry,
                )
            }

            is SeasonUiState.Content -> SeasonBody(
                data = state.data,
                contentPadding = contentPadding,
                onOpenEventDetail = onOpenEventDetail,
            )
        }
    }
}

@Composable
private fun SeasonStateContainer(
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

@Composable
private fun SeasonBody(
    data: SeasonStatsData,
    contentPadding: PaddingValues,
    onOpenEventDetail: (String) -> Unit,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = spacing.x4,
            bottom = spacing.x7,
        ),
        verticalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        item(key = "hero") { SeasonHeroCard(hero = data.hero) }
        item(key = "rounds") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SectionHeader(title = stringResource(R.string.season_rounds_title))
                SectionCard {
                    if (data.rounds.isEmpty()) return@SectionCard
                    data.rounds.forEachIndexed { index, round ->
                        SeasonRoundRow(
                            round = round,
                            onClick = { onOpenEventDetail(round.eventId) },
                        )
                        if (index != data.rounds.lastIndex) SectionDivider()
                    }
                }
            }
        }
        item(key = "members") {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
                SectionHeader(title = stringResource(R.string.season_members_title))
                SectionCard {
                    if (data.members.isEmpty()) return@SectionCard
                    data.members.forEachIndexed { index, member ->
                        SeasonMemberRow(member = member)
                        if (index != data.members.lastIndex) SectionDivider()
                    }
                }
            }
        }
    }
}
