package com.cocwar.next.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.CocWarNumericStyles
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.StoredDataSummary
import kotlinx.coroutines.launch

/**
 * 首页：展示库内真实计数与各功能入口，不做导入/列表/统计的业务计算。
 *
 * v2.0 骨架（UI-DESIGN-SPEC 7.1）：品牌头（无卡）→ 主状态卡 → 快捷入口。
 * 不使用占首屏的欢迎 Banner，也不把三个计数平铺成同等权重的 KPI 卡。
 */
@Composable
fun HomeScreen(
    onOpenImport: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val gameInstalled by viewModel.gameInstalled.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val launchFailedText = stringResource(R.string.home_launch_game_failed)
    HomeContent(
        state = state,
        gameInstalled = gameInstalled,
        onOpenImport = onOpenImport,
        onOpenStats = onOpenStats,
        onLaunchGame = {
            // 启动失败是可预期情况（游戏被卸载/渠道包异常），提示而不崩。
            if (!viewModel.launchGame()) {
                scope.launch { snackbarHostState.showSnackbar(launchFailedText) }
            }
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/** 无状态内容层：便于预览与 Compose 测试，不直接依赖 ViewModel。 */
@Composable
internal fun HomeContent(
    state: HomeUiState,
    onOpenImport: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
    gameInstalled: Boolean = false,
    onLaunchGame: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                // 顶部只留 8dp：状态栏 inset 已由 Scaffold 处理，再叠 16dp 会显得空。
                .padding(horizontal = horizontalPadding, vertical = spacing.x2),
        ) {
            HomeBrandHeader()
            Spacer(modifier = Modifier.height(spacing.x3))
            HomeStatusCard(state = state)
            Spacer(modifier = Modifier.height(spacing.x4))
            // Spec 6.1：截图导入是核心操作，首页必须提供显眼入口；
            // 战争/成员已由底部导航承担，首页不再重复，避免同一目的地两个入口。
            HomeQuickActions(
                gameInstalled = gameInstalled,
                onOpenImport = onOpenImport,
                onOpenStats = onOpenStats,
                onLaunchGame = onLaunchGame,
            )
        }
    }
}

/**
 * 品牌头：部落/工具名 + 副标题，无卡片、无横幅、无右上角入口。
 *
 * 设置入口由底部导航「更多」承担（2026-11-08 用户决定：同一目的地不要两个入口）。
 * 标题用 `headlineMedium` 并标记为无障碍 heading，让它成为读屏的第一个语义落点。
 */
@Composable
private fun HomeBrandHeader() {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            maxLines = 2,
        )
    }
}

/**
 * 主状态卡：焦点数字是战报总数（`display` 等宽数字），其余两个计数降级为行。
 *
 * 加载中不整页转圈，只让这一张卡展示加载态；空库用中性空态而不是「加载失败」。
 */
@Composable
private fun HomeStatusCard(state: HomeUiState) {
    when (state) {
        HomeUiState.Loading -> SectionCard {
            LoadingState(
                message = stringResource(R.string.home_loading),
                compact = true,
            )
        }

        is HomeUiState.Loaded -> SectionCard(title = stringResource(R.string.home_counts_title)) {
            if (state.summary.isEmpty) {
                EmptyState(
                    title = stringResource(R.string.home_empty_title),
                    description = stringResource(R.string.home_empty_description),
                )
            } else {
                LibraryTotals(summary = state.summary)
            }
        }
    }
}

/** 库内计数：1 个焦点数字 + 2 行明细，行间用 1px 线分隔（不再平铺三张 KPI 卡）。 */
@Composable
private fun LibraryTotals(summary: StoredDataSummary) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        Text(
            text = summary.warEventCount.toString(),
            style = CocWarNumericStyles.display,
            color = colors.textPrimary,
            textAlign = TextAlign.Start,
        )
        Text(
            text = stringResource(R.string.home_count_events),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            modifier = Modifier.padding(bottom = spacing.x1),
        )
    }
    Spacer(modifier = Modifier.height(spacing.x3))
    SectionDivider()
    CountRow(label = stringResource(R.string.home_count_members), count = summary.memberCount)
    SectionDivider()
    CountRow(label = stringResource(R.string.home_count_roster), count = summary.rosterCount)
}

/** 单行计数：行高走 `rowSingleLine` Token，数字用等宽 Token 并右对齐。 */
@Composable
private fun CountRow(label: String, count: Int) {
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowSingleLine),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = colors.textPrimary,
        )
        Text(
            text = count.toString(),
            style = CocWarNumericStyles.title,
            color = colors.textPrimary,
            textAlign = TextAlign.End,
        )
    }
}

/** 快捷入口：导入（主操作）与统计并排两列，未安装游戏时不显示「启动游戏」。 */
@Composable
private fun HomeQuickActions(
    gameInstalled: Boolean,
    onOpenImport: () -> Unit,
    onOpenStats: () -> Unit,
    onLaunchGame: () -> Unit,
) {
    val spacing = LocalSpacing.current
    SectionCard(title = stringResource(R.string.home_quick_actions_title)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            PrimaryButton(
                text = stringResource(R.string.home_action_import),
                onClick = onOpenImport,
                leadingIcon = Icons.Outlined.Add,
                fillMaxWidth = true,
                modifier = Modifier.weight(2f),
            )
            SecondaryButton(
                text = stringResource(R.string.home_action_stats),
                onClick = onOpenStats,
                fillMaxWidth = true,
                modifier = Modifier.weight(1f),
            )
        }
        if (gameInstalled) {
            Spacer(modifier = Modifier.height(spacing.x3))
            SecondaryButton(
                text = stringResource(R.string.home_action_launch_game),
                onClick = onLaunchGame,
                leadingIcon = Icons.AutoMirrored.Outlined.List,
                fillMaxWidth = true,
            )
        }
    }
}
