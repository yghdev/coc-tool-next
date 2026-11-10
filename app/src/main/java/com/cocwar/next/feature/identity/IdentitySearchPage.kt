package com.cocwar.next.feature.identity

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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

/**
 * 成员身份搜索页（PRD FR-6.6 / 6.7）。
 *
 * 为什么不做成独立导航目的地：搜索只是「全部成员」的一个临时视图，进入/退出都不改变
 * 页面身份（系统返回先退搜索、再退页面），因此由 [IdentityContent] 内的 searchMode
 * 状态切换，不新增路由——app 层导航图无需感知。
 *
 * 关键字仍走 [IdentityViewModel.onMemberSearchChange]，过滤规则（不区分大小写子串）
 * 只在 [buildIdentityContent] 一处；[IdentityUiState.Content.members] 即搜索结果。
 *
 * 键盘遮挡：本页不套独立 Scaffold，软键盘由 [IdentityContent] 页面级 imePadding
 * 承担（全页只加一处，不在子组件叠加 padding）。
 */
@Composable
internal fun IdentitySearchPage(
    content: IdentityUiState.Content,
    actions: IdentityActions,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 系统返回键同样退出搜索并清空关键字，避免一步退掉整页（FR-6.6）。
    BackHandler(onBack = onExit)
    if (content.members.isEmpty()) {
        IdentityTabEmpty(
            title = stringResource(R.string.identity_member_search_empty_title),
            description = stringResource(R.string.identity_member_search_empty_description),
            modifier = modifier,
            actionLabel = stringResource(R.string.identity_member_search_empty_clear),
            onAction = { actions.onMemberSearchChange("") },
        )
    } else {
        IdentityMemberList(
            members = content.members,
            rosterMemberIds = content.rosterMemberIds,
            onOpenRename = actions.onOpenRename,
            onOpenMergeTargetPicker = actions.onOpenMergeTargetPicker,
            modifier = modifier.fillMaxSize(),
        )
    }
}

/**
 * 搜索页顶栏：左侧退出（回「全部成员」），中间输入框。
 *
 * 与 [com.cocwar.next.core.ui.components.AppTopBar] 同高同底色，视觉上仍是「顶部栏 +
 * 返回」，只是标题位换成可输入框——标题位不接受 Composable，故在本页内组合。
 */
@Composable
internal fun IdentitySearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = sizes.topBarHeight)
                .padding(
                    start = spacing.x1,
                    end = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                    top = spacing.x1,
                    bottom = spacing.x1,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onExit) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.identity_search_close),
                )
            }
            IdentitySearchField(
                query = query,
                onQueryChange = onQueryChange,
                modifier = Modifier.weight(1f),
            )
        }
        SectionDivider()
    }
}

/** 搜索输入框：描边形态与旧的列表筛选框一致（圆角/焦点色走 Token），多一个自动聚焦。 */
@Composable
private fun IdentitySearchField(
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
                text = stringResource(R.string.identity_search_hint),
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
                        contentDescription = stringResource(R.string.identity_search_clear),
                        modifier = Modifier.size(sizes.iconMedium),
                        tint = colors.textTertiary,
                    )
                }
            }
        },
        singleLine = true,
        shape = shapes.input,
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            cursorColor = colors.accent,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}
