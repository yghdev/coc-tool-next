package com.cocwar.next.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.BuildConfig
import com.cocwar.next.R
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 设置页：「外观 + 数据管理 + 关于」，不做显示密度、截图工具等后续设置（PRD FR-10）。
 *
 * @param onNavigateBack 返回上一页。
 * @param onOpenDataManagement 进入数据管理页（备份导出/导入，PRD FR-8.1 / 8.2 / 8.3）；
 *   导航由 app/ 层注入，本页不持有路由。
 */
@Composable
fun SettingsScreen(
    onNavigateBack: (() -> Unit)? = null,
    onOpenDataManagement: () -> Unit = {},
    onOpenIdentity: () -> Unit = {},
    onOpenCloudOcr: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenScreenshotTools: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    SettingsContent(
        themeMode = themeMode,
        onThemeModeSelected = viewModel::setThemeMode,
        onNavigateBack = onNavigateBack,
        onOpenDataManagement = onOpenDataManagement,
        onOpenIdentity = onOpenIdentity,
        onOpenCloudOcr = onOpenCloudOcr,
        onOpenGuide = onOpenGuide,
        onOpenScreenshotTools = onOpenScreenshotTools,
        modifier = modifier,
    )
}

/** 无状态内容层：主题选择与入口回调由上层驱动。 */
@Composable
internal fun SettingsContent(
    themeMode: ThemeMode,
    onThemeModeSelected: (ThemeMode) -> Unit,
    onNavigateBack: (() -> Unit)?,
    onOpenDataManagement: () -> Unit,
    onOpenIdentity: () -> Unit,
    onOpenCloudOcr: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenScreenshotTools: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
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
        ) {
            SectionHeader(text = stringResource(R.string.settings_theme_title))
            ThemeMode.entries.forEach { mode ->
                ThemeModeRow(
                    mode = mode,
                    selected = mode == themeMode,
                    onSelect = { onThemeModeSelected(mode) },
                )
            }
            Spacer(modifier = Modifier.height(spacing.x6))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(spacing.x6))
            SectionHeader(text = stringResource(R.string.settings_data_section))
            DataManagementEntryRow(onOpenDataManagement = onOpenDataManagement)
            IdentityEntryRow(onOpenIdentity = onOpenIdentity)
            CloudOcrEntryRow(onOpenCloudOcr = onOpenCloudOcr)
            Spacer(modifier = Modifier.height(spacing.x6))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(spacing.x6))
            SectionHeader(text = stringResource(R.string.settings_guide_section))
            UsageGuideEntryRow(onOpenGuide = onOpenGuide)
            Spacer(modifier = Modifier.height(spacing.x6))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(spacing.x6))
            SectionHeader(text = stringResource(R.string.settings_tools_section))
            ScreenshotToolsEntryRow(onOpenScreenshotTools = onOpenScreenshotTools)
            Spacer(modifier = Modifier.height(spacing.x6))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(spacing.x6))
            SectionHeader(text = stringResource(R.string.settings_about_title))
            AboutVersionRow()
        }
    }
}

/** 数据管理入口（PRD FR-8.1 / 8.2 / 8.8）：备份是唯一后路，入口必须显眼可点。 */
@Composable
private fun DataManagementEntryRow(onOpenDataManagement: () -> Unit) {
    SettingsEntryRow(
        title = stringResource(R.string.settings_data_management_title),
        description = stringResource(R.string.settings_data_management_description),
        onClick = onOpenDataManagement,
    )
}

/** 云端 OCR 配置入口（M4：可选云通道，需用户配置 Key）。 */
@Composable
private fun CloudOcrEntryRow(onOpenCloudOcr: () -> Unit) {
    SettingsEntryRow(
        title = stringResource(R.string.settings_cloud_ocr_title),
        description = stringResource(R.string.settings_cloud_ocr_description),
        onClick = onOpenCloudOcr,
    )
}

/** 成员身份管理入口（PRD FR-6.10：设置 → 成员身份）。 */
@Composable
private fun IdentityEntryRow(onOpenIdentity: () -> Unit) {
    SettingsEntryRow(
        title = stringResource(R.string.settings_identity_title),
        description = stringResource(R.string.settings_identity_description),
        onClick = onOpenIdentity,
    )
}

/** 截图工具入口：悬浮球、无障碍截屏、图库都在独立页面里。 */
@Composable
private fun ScreenshotToolsEntryRow(onOpenScreenshotTools: () -> Unit) {
    SettingsEntryRow(
        title = stringResource(R.string.settings_screenshot_tools_title),
        description = stringResource(R.string.settings_screenshot_tools_summary),
        onClick = onOpenScreenshotTools,
    )
}

/** 使用说明入口（PRD FR-12.1：全应用唯一入口，业务页面不加帮助浮层）。 */
@Composable
private fun UsageGuideEntryRow(onOpenGuide: () -> Unit) {
    SettingsEntryRow(
        title = stringResource(R.string.settings_guide_title),
        description = stringResource(R.string.settings_guide_description),
        onClick = onOpenGuide,
    )
}

/** 设置页统一入口行：标题 + 描述 + 右箭头，最小触控 48dp（PRD 8.7）。 */
@Composable
private fun SettingsEntryRow(
    title: String,
    description: String,
    onClick: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = LocalSpacing.current.x2),
    )
}

@Composable
private fun ThemeModeRow(
    mode: ThemeMode,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // PRD 8.7：最小触控区由 Token 提供。
            .heightIn(min = sizes.minTouchTarget)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onSelect,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 点击目标由整行承担，避免出现「点文字无效、点圆点有效」的不一致。
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(spacing.x4))
        Text(
            text = stringResource(mode.labelRes()),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun AboutVersionRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.settings_version_label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = BuildConfig.VERSION_NAME,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 主题模式的界面文案统一映射，避免在 Composable 里散落 when 分支。 */
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system
    ThemeMode.LIGHT -> R.string.theme_mode_light
    ThemeMode.DARK -> R.string.theme_mode_dark
}
