package com.cocwar.next.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.BuildConfig
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.feature.update.UpdateChannelRow
import com.cocwar.next.feature.update.UpdateHeader
import com.cocwar.next.feature.update.UpdateUiState

/**
 * 设置页（底部导航「设置」）：「外观 + 数据 + 帮助 + 工具 + 关于」，不做显示密度等后续设置（PRD FR-10）。
 *
 * v2.0 形态（UI-DESIGN-SPEC 4.4 / 7.7）：iOS 式分组设置——每个分组一张 `SectionCard`，
 * 组内每行 = 32dp 图标容器 + 标签（+ 可选副文案）+ 右箭头，行间 1px 分隔线。
 * 危险操作（清空等）不在本页，仍在数据管理页用 `ConfirmDialog` 二次确认。
 *
 * @param onNavigateBack 返回上一页（一级 tab 传入 null，不显示返回箭头）。
 * @param onOpenDataManagement 进入数据管理页（备份导出/导入，PRD FR-8.1 / 8.2 / 8.3）；
 *   导航由 app/ 层注入，本页不持有路由。
 */
@Composable
fun SettingsScreen(
    onNavigateBack: (() -> Unit)? = null,
    onOpenDataManagement: () -> Unit = {},
    onOpenDataOverview: () -> Unit = {},
    onOpenIdentity: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenScreenshotTools: () -> Unit = {},
    onOpenOcrKeys: () -> Unit = {},
    /** 应用内更新的状态与动作（PRD FR-13）：由导航壳持有，离开设置页后状态不丢。 */
    updateState: UpdateUiState = UpdateUiState(installedVersionName = BuildConfig.VERSION_NAME),
    onCheckUpdate: () -> Unit = {},
    onOpenUpdateChannel: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val lastExportAt by viewModel.lastExportAt.collectAsStateWithLifecycle()
    // 调试入口只在 debug 构建里取 VM：release 不编译这段，测试环境也不会因缺 Hilt 容器崩溃。
    val sampleViewModel: SampleDataViewModel? = if (BuildConfig.DEBUG) hiltViewModel() else null
    val seedMessage by (sampleViewModel?.message ?: kotlinx.coroutines.flow.MutableStateFlow<String?>(null))
        .collectAsStateWithLifecycle()
    SettingsContent(
        debugSeedMessage = seedMessage,
        onDebugSeed = sampleViewModel?.let { vm -> { vm.seed() } },
        themeMode = themeMode,
        lastExportAt = lastExportAt,
        onThemeModeSelected = viewModel::setThemeMode,
        onNavigateBack = onNavigateBack,
        onOpenDataManagement = onOpenDataManagement,
        onOpenDataOverview = onOpenDataOverview,
        onOpenIdentity = onOpenIdentity,
        onOpenGuide = onOpenGuide,
        onOpenScreenshotTools = onOpenScreenshotTools,
        onOpenOcrKeys = onOpenOcrKeys,
        updateState = updateState,
        onCheckUpdate = onCheckUpdate,
        onOpenUpdateChannel = onOpenUpdateChannel,
        modifier = modifier,
    )
}

/** 无状态内容层：主题选择与入口回调由上层驱动。 */
@Composable
internal fun SettingsContent(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    lastExportAt: Long? = null,
    debugSeedMessage: String? = null,
    onDebugSeed: (() -> Unit)? = null,
    onNavigateBack: (() -> Unit)?,
    onOpenDataManagement: () -> Unit,
    onOpenDataOverview: () -> Unit = {},
    onOpenIdentity: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenScreenshotTools: () -> Unit = {},
    onOpenOcrKeys: () -> Unit = {},
    updateState: UpdateUiState = UpdateUiState(installedVersionName = BuildConfig.VERSION_NAME),
    onCheckUpdate: () -> Unit = {},
    onOpenUpdateChannel: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            AppTopBar(
                title = stringResource(R.string.settings_title),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalPadding, vertical = spacing.x4),
            verticalArrangement = Arrangement.spacedBy(spacing.x6),
        ) {
            // v2.4：备份状态卡置顶——它是全产品唯一后路，不该埋在二级页里。
            BackupStatusCard(lastExportAt = lastExportAt, onBackup = onOpenDataManagement)
            SettingsGroup(title = stringResource(R.string.settings_data_section)) {
                // 数据管理是唯一后路（PRD FR-8.1），但仍是普通行：危险动作在目标页面确认。
                SettingsRow(
                    title = stringResource(R.string.settings_data_management_title),
                    description = stringResource(R.string.settings_data_management_description),
                    icon = Icons.Outlined.Share,
                    onClick = onOpenDataManagement,
                )
                SettingsRowDivider()
                SettingsRow(
                    title = stringResource(R.string.settings_data_overview_title),
                    description = stringResource(R.string.settings_data_overview_description),
                    icon = Icons.Outlined.Info,
                    onClick = onOpenDataOverview,
                )
            }
            SettingsGroup(title = stringResource(R.string.settings_identity_section)) {
                SettingsRow(
                    title = stringResource(R.string.settings_identity_title),
                    description = stringResource(R.string.settings_identity_description),
                    icon = Icons.Outlined.Person,
                    onClick = onOpenIdentity,
                )
            }
            SettingsGroup(title = stringResource(R.string.settings_tools_section)) {
                SettingsRow(
                    title = stringResource(R.string.settings_screenshot_tools_title),
                    description = stringResource(R.string.settings_screenshot_tools_summary),
                    icon = Icons.Outlined.Build,
                    onClick = onOpenScreenshotTools,
                )
                SettingsRowDivider()
                SettingsRow(
                    // PRD v3.5 FR-7.2：在线识别恢复，Key 配置入口保留。
                    title = stringResource(R.string.settings_ocr_title),
                    description = stringResource(R.string.settings_ocr_keys_summary),
                    icon = Icons.Outlined.Search,
                    onClick = onOpenOcrKeys,
                )
            }
            SettingsGroup(title = stringResource(R.string.settings_guide_section)) {
                // 使用说明是全应用唯一入口（PRD FR-12.1），业务页面不加帮助浮层。
                SettingsRow(
                    title = stringResource(R.string.settings_guide_title),
                    description = stringResource(R.string.settings_guide_description),
                    icon = Icons.Outlined.List,
                    onClick = onOpenGuide,
                )
            }
            ThemeGroup(themeMode = themeMode, onThemeModeSelected = onThemeModeSelected)
            // FR-13.4 / 13.6：版本行是更新入口，紧跟一行「更新渠道」；先看见自己在什么版本，
            // 再决定要不要收预览版。
            SettingsGroup(title = stringResource(R.string.settings_about_title)) {
                UpdateHeader(state = updateState, onCheck = onCheckUpdate)
                SettingsRowDivider()
                UpdateChannelRow(
                    channel = updateState.channel,
                    isDefault = updateState.channelIsDefault,
                    onClick = onOpenUpdateChannel,
                    enabled = updateState.canSwitchChannel,
                )
            }
            if (onDebugSeed != null) {
                DebugSeedSection(message = debugSeedMessage, onSeed = onDebugSeed)
            }
        }
    }
}

/**
 * 调试分区（仅 debug 构建）：一键写入示例数据，用来把真机与设计稿逐屏并排比对。
 * release 构建里这段不会编译进 UI（BuildConfig.DEBUG 为编译期常量）。
 */
@Composable
private fun DebugSeedSection(message: String?, onSeed: () -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_debug_section)) {
        SettingsRow(
            title = stringResource(R.string.settings_debug_seed_title),
            description = message ?: stringResource(R.string.settings_debug_seed_description),
            icon = Icons.Outlined.Build,
            onClick = onSeed,
        )
    }
}

/** 外观分组：三选一，行尾用单选圆点而不是箭头（选中即生效，不需要确认）。 */
@Composable
private fun ThemeGroup(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
) {
    SettingsGroup(title = stringResource(R.string.settings_appearance_section)) {
        ThemeMode.entries.forEach { mode ->
            SettingsRow(
                title = stringResource(mode.labelRes()),
                onClick = { onThemeModeSelected(mode) },
                selectionRole = Role.RadioButton,
                selected = mode == themeMode,
                trailing = { RadioButton(selected = mode == themeMode, onClick = null) },
            )
            SettingsRowDivider()
        }
    }
}

/** 一个设置分组 = 分组标题 + 一张白卡；卡内只放行与分隔线，不再嵌第二层卡片。 */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = LocalSpacing.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
        SectionHeader(title = title)
        SectionCard(contentPadding = PaddingValues()) {
            content()
        }
    }
}

/** 行间分隔线：左侧与行内容对齐（内缩 16dp），右侧到卡片边缘（spec 7.8）。 */
@Composable
private fun SettingsRowDivider() {
    SectionDivider(inset = true)
}

/**
 * 设置行：图标容器 + 标签（+ 可选副文案）+ 行尾区（箭头 / 单选 / 数值）。
 *
 * 行高走 Token：单行 `rowSingleLine`（56dp），带副文案 `rowTwoLine`（72dp）（spec 4.1.1）。
 * 图标容器 28dp + `surfaceSecondary` 底 + `inset` 圆角；图标 18dp。
 *
 * @param onClick 为 null 时该行不可点（如「版本」这类只读信息行）
 * @param selectionRole 非空时按单选语义处理（外观三选一），而不是普通点按
 * @param trailing 行尾自定义内容；为空且可点时渲染 chevron
 */
@Composable
private fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    description: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    selectionRole: Role? = null,
    selected: Boolean = false,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val interaction = when {
        onClick == null -> Modifier
        selectionRole != null -> Modifier.selectable(
            selected = selected,
            role = selectionRole,
            onClick = onClick,
        )
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = if (description == null) sizes.rowSingleLine else sizes.rowTwoLine)
            .then(interaction)
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(sizes.iconContainerSize)
                    .background(color = colors.surfaceSecondary, shape = shapes.inset),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.chevronSize),
                    tint = colors.textSecondary,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(sizes.chevronSize),
                tint = colors.textTertiary,
            )
        }
    }
}

/** 主题模式的界面文案统一映射，避免在 Composable 里散落 when 分支。 */
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system
    ThemeMode.LIGHT -> R.string.theme_mode_light
    ThemeMode.DARK -> R.string.theme_mode_dark
}
