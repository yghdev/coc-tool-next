package com.cocwar.next.core.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.PrimaryButtonTone
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarPreviewTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 基础操作类组件的 Preview（UI-DESIGN-SPEC 14.4）。
 *
 * 约定：
 * - 所有 Preview 只通过统一主题 [CocWarPreviewTheme] 取色，组件样式一律来自组件与 Token；
 * - Preview 只传真实业务中文与状态，不在预览里硬编码颜色/字号/圆角；
 * - 每个组件都有浅色 + 深色两个 Preview，并覆盖禁用/加载等边界状态。
 */

/** Preview 统一容器：主题 + 页面背景 + 安全内边距，内容可纵向滚动。 */
@Composable
internal fun PreviewScaffold(
    darkTheme: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    CocWarPreviewTheme(darkTheme = darkTheme) {
        Surface(
            modifier = modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(LocalSpacing.current.x4),
                verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3),
                content = content,
            )
        }
    }
}

/** 预览里的分区标签，帮助一眼区分状态组。 */
@Composable
internal fun PreviewLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = LocalCocWarColors.current.textTertiary,
    )
}

/** 横向排列多个组件时的统一间距容器。 */
@Composable
internal fun PreviewRow(content: @Composable RowScope.() -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
        content = content,
    )
}

// ---------------------------------------------------------------------------
// AppTopBar（UI-DESIGN-SPEC 6.3 / 8）
// ---------------------------------------------------------------------------

@Composable
private fun AppTopBarStates() {
    PreviewLabel(text = "带返回 + 页面操作")
    AppTopBar(
        title = "战报列表",
        onNavigateBack = {},
        backContentDescription = "返回",
        actions = {
            IconButton(onClick = {}) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = "导入战报")
            }
        },
    )
    PreviewLabel(text = "无返回（根页面）")
    AppTopBar(title = "设置")
}

@Preview(name = "AppTopBar · 浅色", showBackground = true, widthDp = 411, heightDp = 200)
@Composable
private fun AppTopBarLightPreview() {
    PreviewScaffold(darkTheme = false) { AppTopBarStates() }
}

@Preview(name = "AppTopBar · 深色", showBackground = true, widthDp = 411, heightDp = 200)
@Composable
private fun AppTopBarDarkPreview() {
    PreviewScaffold(darkTheme = true) { AppTopBarStates() }
}

// ---------------------------------------------------------------------------
// PrimaryButton（UI-DESIGN-SPEC 8 / 9 Disabled、Loading）
// ---------------------------------------------------------------------------

@Composable
private fun PrimaryButtonStates() {
    PreviewLabel(text = "正常 / 加载中 / 禁用")
    PrimaryButton(
        text = "导出备份",
        onClick = {},
        leadingIcon = Icons.Outlined.Share,
        fillMaxWidth = true,
    )
    PrimaryButton(
        text = "正在导出…",
        onClick = {},
        loading = true,
        fillMaxWidth = true,
    )
    PrimaryButton(
        text = "导出备份",
        onClick = {},
        enabled = false,
        fillMaxWidth = true,
    )
    PreviewLabel(text = "二级页浅色主操作（tonal）")
    PreviewRow {
        PrimaryButton(
            text = "浅色主操作",
            onClick = {},
            tone = PrimaryButtonTone.Tonal,
        )
        PrimaryButton(
            text = "浅色主操作（禁用）",
            onClick = {},
            enabled = false,
            tone = PrimaryButtonTone.Tonal,
        )
    }
}

@Preview(name = "PrimaryButton · 浅色", showBackground = true, widthDp = 411, heightDp = 260)
@Composable
private fun PrimaryButtonLightPreview() {
    PreviewScaffold(darkTheme = false) { PrimaryButtonStates() }
}

@Preview(name = "PrimaryButton · 深色", showBackground = true, widthDp = 411, heightDp = 260)
@Composable
private fun PrimaryButtonDarkPreview() {
    PreviewScaffold(darkTheme = true) { PrimaryButtonStates() }
}

// ---------------------------------------------------------------------------
// SecondaryButton（UI-DESIGN-SPEC 8 / 9 Disabled）
// ---------------------------------------------------------------------------

@Composable
private fun SecondaryButtonStates() {
    PreviewLabel(text = "正常 / 带图标 / 禁用")
    PreviewRow {
        SecondaryButton(text = "取消", onClick = {})
        SecondaryButton(
            text = "切换类型",
            onClick = {},
            leadingIcon = Icons.Outlined.Info,
        )
    }
    SecondaryButton(
        text = "查看全部",
        onClick = {},
        enabled = false,
        fillMaxWidth = true,
    )
}

@Preview(name = "SecondaryButton · 浅色", showBackground = true, widthDp = 411, heightDp = 240)
@Composable
private fun SecondaryButtonLightPreview() {
    PreviewScaffold(darkTheme = false) { SecondaryButtonStates() }
}

@Preview(name = "SecondaryButton · 深色", showBackground = true, widthDp = 411, heightDp = 240)
@Composable
private fun SecondaryButtonDarkPreview() {
    PreviewScaffold(darkTheme = true) { SecondaryButtonStates() }
}

// ---------------------------------------------------------------------------
// StatusChip（UI-DESIGN-SPEC 2.2 / 8，全部 6 种 tone）
// ---------------------------------------------------------------------------

@Composable
private fun StatusChipStates() {
    PreviewLabel(text = "中性 / 成功 / 提醒")
    PreviewRow {
        StatusChip(label = "未开始", tone = StatusTone.Neutral)
        StatusChip(label = "已确认", tone = StatusTone.Positive)
        StatusChip(label = "待确认", tone = StatusTone.Warning)
    }
    PreviewLabel(text = "错误 / 信息 / 选中")
    PreviewRow {
        StatusChip(label = "校验失败", tone = StatusTone.Danger)
        StatusChip(label = "自动匹配", tone = StatusTone.Info)
        StatusChip(label = "本月", tone = StatusTone.Selected)
    }
    PreviewLabel(text = "带图标的状态（文字 + 形状 + 颜色三重表达）")
    PreviewRow {
        StatusChip(label = "已删除", tone = StatusTone.Danger, leadingIcon = Icons.Outlined.Delete)
        StatusChip(label = "已确认", tone = StatusTone.Positive, leadingIcon = Icons.Outlined.Info)
    }
}

@Preview(name = "StatusChip · 浅色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun StatusChipLightPreview() {
    PreviewScaffold(darkTheme = false) { StatusChipStates() }
}

@Preview(name = "StatusChip · 深色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun StatusChipDarkPreview() {
    PreviewScaffold(darkTheme = true) { StatusChipStates() }
}

// ---------------------------------------------------------------------------
// SectionHeader（UI-DESIGN-SPEC 8 / 4.2）
// ---------------------------------------------------------------------------

@Composable
private fun SectionHeaderStates() {
    PreviewLabel(text = "仅标题")
    SectionHeader(title = "本月概况")
    PreviewLabel(text = "标题 + 副标题")
    SectionHeader(title = "联赛进度", subtitle = "2026年11月 · 已录 3 / 7 场")
    PreviewLabel(text = "标题 + 副标题 + 右侧操作")
    SectionHeader(
        title = "成员数据",
        subtitle = "按出刀场次排序",
        action = {
            TextButton(onClick = {}) {
                Text(text = "查看全部")
            }
        },
    )
}

@Preview(name = "SectionHeader · 浅色", showBackground = true, widthDp = 411, heightDp = 260)
@Composable
private fun SectionHeaderLightPreview() {
    PreviewScaffold(darkTheme = false) { SectionHeaderStates() }
}

@Preview(name = "SectionHeader · 深色", showBackground = true, widthDp = 411, heightDp = 260)
@Composable
private fun SectionHeaderDarkPreview() {
    PreviewScaffold(darkTheme = true) { SectionHeaderStates() }
}

/** 供 Gallery 复用：标题栏样张（不额外套 Preview 容器）。 */
@Composable
internal fun GalleryAppTopBar() {
    AppTopBar(
        title = "战报列表",
        onNavigateBack = {},
        actions = {
            IconButton(onClick = {}) {
                Icon(imageVector = Icons.Outlined.Add, contentDescription = "导入战报")
            }
        },
    )
}

/** 供 Gallery 复用：按钮行样张。 */
@Composable
internal fun GalleryButtons() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
    ) {
        PrimaryButton(text = "导出备份", onClick = {}, fillMaxWidth = true)
        PrimaryButton(text = "正在保存…", onClick = {}, loading = true, fillMaxWidth = true)
        PreviewRow {
            SecondaryButton(text = "取消", onClick = {})
            SecondaryButton(text = "切换类型", onClick = {}, enabled = false)
        }
    }
}
