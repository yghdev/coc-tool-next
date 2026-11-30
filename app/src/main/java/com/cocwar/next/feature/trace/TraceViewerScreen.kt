package com.cocwar.next.feature.trace

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 上传行溯源图查看页（PRD FR-7.7）。
 *
 * 只做一件事：把当初实际上传的行条带长图原样铺出来，供用户与识别结果逐行比对。
 * 不叠加任何卡片或描边——图本身就是证据，多余的框会干扰对行。
 */
@Composable
fun TraceViewerScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TraceViewerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    TraceViewerContent(state = state, onNavigateBack = onNavigateBack, modifier = modifier)
}

/** 无状态内容层：便于预览与 Compose 测试。 */
@Composable
internal fun TraceViewerContent(
    state: TraceViewerUiState,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = when (state) {
                    is TraceViewerUiState.Content -> stringResource(
                        R.string.trace_title_with_rows,
                        state.trace.rowCount,
                    )
                    else -> stringResource(R.string.trace_title)
                },
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        when (state) {
            TraceViewerUiState.Loading -> LoadingState(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
                message = stringResource(R.string.trace_loading),
            )

            TraceViewerUiState.Missing -> EmptyState(
                modifier = Modifier.fillMaxSize().padding(contentPadding),
                title = stringResource(R.string.trace_missing_title),
                description = stringResource(R.string.trace_missing_description),
            )

            is TraceViewerUiState.Content -> TraceImage(
                state = state,
                contentPadding = contentPadding,
                horizontalPadding = horizontalPadding,
                verticalPadding = spacing.x2,
            )
        }
    }
}

@Composable
private fun TraceImage(
    state: TraceViewerUiState.Content,
    contentPadding: androidx.compose.foundation.layout.PaddingValues,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    verticalPadding: androidx.compose.ui.unit.Dp,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, state.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(state.path)?.asImageBitmap() }.getOrNull()
        }
    }
    val scroll = rememberScrollState()
    Column(modifier = Modifier.fillMaxSize().padding(contentPadding)) {
        Text(
            text = stringResource(R.string.trace_description, state.trace.rowCount),
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = verticalPadding),
            style = MaterialTheme.typography.bodySmall,
            color = LocalCocWarColors.current.textSecondary,
        )
        Box(modifier = Modifier.fillMaxSize()) {
            val image = bitmap
            if (image == null) {
                LoadingState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.trace_loading),
                )
            } else {
                Image(
                    bitmap = image,
                    contentDescription = stringResource(R.string.trace_image_description),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(scroll)
                        .padding(horizontal = horizontalPadding),
                    contentScale = ContentScale.FillWidth,
                )
            }
        }
    }
}
