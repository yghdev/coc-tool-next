package com.cocwar.next.feature.roster

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.model.RosterMember

/**
 * 花名册搜索页（PRD FR-6.1）。
 *
 * 为什么不做成独立导航目的地：搜索只是花名册列表的一个临时视图，进入/退出都不改变
 * 页面身份（系统返回先退搜索、再退页面），因此由 [RosterContent] 内的 searchMode
 * 状态切换，不新增路由——app 层导航图无需感知。
 *
 * 搜索关键字仍走 [RosterViewModel] 的 filterQuery，结果复用
 * [RosterUiState.Content.visible]，所以过滤规则（不区分大小写子串）只有 domain 一处。
 *
 * 键盘遮挡：本页不套独立 Scaffold，软键盘由 [RosterContent] 页面级 imePadding
 * 承担（P1-1 全页只加一处，不在子组件叠加 padding）。
 */
@Composable
internal fun RosterSearchPage(
    rosterCount: Int,
    members: List<RosterMember>,
    onQueryChange: (String) -> Unit,
    onExit: () -> Unit,
    onOpenDetail: (RosterMember) -> Unit,
    onOpenRolePicker: (RosterMember) -> Unit,
    onRequestRemove: (RosterMember) -> Unit,
) {
    // 系统返回键同样退出搜索并清空关键字，避免一步退掉整页（FR-6.1）。
    BackHandler(onBack = onExit)
    if (members.isEmpty()) {
        RosterFilterEmptyState(onClear = { onQueryChange("") })
    } else {
        RosterGroupedList(
            rosterCount = rosterCount,
            members = members,
            onOpenDetail = onOpenDetail,
            onOpenRolePicker = onOpenRolePicker,
            onRequestRemove = onRequestRemove,
        )
    }
}

/**
 * 搜索页顶栏：左侧退出（回列表），中间输入框，右侧留空。
 *
 * 输入框进入即自动聚焦并拉起软键盘——点搜索就该能直接打字。
 */
@Composable
internal fun RosterSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val configuration = LocalConfiguration.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            // 自绘顶栏必须自己避让状态栏（enableEdgeToEdge；与 AppTopBar 的 windowInsets 对齐）。
            .windowInsetsPadding(
                WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.topBarHeight)
                .padding(
                    start = spacing.x1,
                    end = pageHorizontalPadding(configuration.screenWidthDp),
                    top = spacing.x1,
                    bottom = spacing.x1,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExit) {
                // 与 AppTopBar 的返回图标一致，视觉上仍是「顶部栏 + 返回」。
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.roster_search_close),
                )
            }
            RosterSearchField(
                query = query,
                onQueryChange = onQueryChange,
                modifier = Modifier.weight(1f),
            )
        }
        SectionDivider()
    }
}

/** 搜索输入框：沿用列表页旧筛选框的描边形态（12dp 圆角 token），多一个自动聚焦。 */
@Composable
private fun RosterSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    // 进入搜索页即聚焦：LaunchedEffect 在布局之后派发，此时输入框已挂载。
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester),
        placeholder = {
            Text(
                text = stringResource(R.string.roster_search_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(sizes.iconMedium),
                tint = colors.textTertiary,
            )
        },
        trailingIcon = {
            if (query.isNotBlank()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = stringResource(R.string.roster_search_clear),
                        modifier = Modifier.size(sizes.iconMedium),
                        tint = colors.textTertiary,
                    )
                }
            }
        },
        singleLine = true,
        shape = shapes.input,
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}
