package com.cocwar.next.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.List
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.cocwar.next.R
import com.cocwar.next.domain.model.StoredDataSummary

/**
 * 首页：本阶段只展示库内真实计数与空态入口，不做任何导入/列表/统计功能。
 *
 * @param onOpenSettings 进入设置页（主题切换）。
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

/** 无状态内容层：便于预览与后续 Compose 测试，不直接依赖 ViewModel。 */
@OptIn(ExperimentalMaterial3Api::class)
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.home_title)) },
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(20.dp))
            Row(horizontalArrangement = spacedBy(12.dp)) {
                Button(onClick = onOpenImport) {
                    Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.home_action_import))
                }
                OutlinedButton(onClick = onOpenEventList) {
                    Icon(imageVector = Icons.Outlined.List, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = stringResource(R.string.home_action_event_list))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = spacedBy(12.dp)) {
                OutlinedButton(onClick = onOpenStats) {
                    Text(text = stringResource(R.string.home_action_stats))
                }
                OutlinedButton(onClick = onOpenRoster) {
                    Text(text = stringResource(R.string.home_action_roster))
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
            when (state) {
                HomeUiState.Loading -> LoadingBlock()
                is HomeUiState.Loaded -> LoadedBlock(summary = state.summary)
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator()
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = stringResource(R.string.home_loading),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun LoadedBlock(summary: StoredDataSummary) {
    if (summary.isEmpty) {
        EmptyState()
    } else {
        StoredDataCounts(summary = summary)
    }
}

@Composable
private fun EmptyState() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_empty_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_empty_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StoredDataCounts(summary: StoredDataSummary) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.home_counts_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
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
