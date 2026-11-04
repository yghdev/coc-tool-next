package com.cocwar.next.core.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.components.StatTone
import com.cocwar.next.core.ui.theme.CocWarPreviewTheme
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 数据展示与状态组件的 Preview（UI-DESIGN-SPEC 3.3 / 5.3 / 9）。
 *
 * 重点覆盖口径与边界：
 * - [StarRating] 明确标注「有效贡献」与「原始攻击星数」，不允许靠颜色猜口径（spec 5.3）；
 * - [StatItem] 覆盖普通/强调/单位/caption 与 4 种语义色；
 * - 空态/错误态/加载态区分「没数据」与「出错了」，错误态必须可重试。
 */

// ---------------------------------------------------------------------------
// StatItem（UI-DESIGN-SPEC 8 / 3.3）
// ---------------------------------------------------------------------------

@Composable
private fun StatItemStates() {
    PreviewLabel(text = "普通 / 强调 / 单位 / 口径说明")
    StatItem(label = "总星数", value = "87", unit = "星", caption = "有效贡献")
    StatItem(label = "出刀人数", value = "48", unit = "人", emphasis = true)
    PreviewLabel(text = "语义色：成功 / 提醒 / 危险")
    StatItem(label = "三星率", value = "62.5", unit = "%", tone = StatTone.Positive)
    StatItem(label = "空刀人数", value = "2", unit = "人", tone = StatTone.Warning)
    StatItem(
        label = "待确认身份",
        value = "3",
        unit = "条",
        caption = "自动匹配，可能不准",
        tone = StatTone.Danger,
    )
}

@Preview(name = "StatItem · 浅色", showBackground = true, widthDp = 411, heightDp = 380)
@Composable
private fun StatItemLightPreview() {
    PreviewScaffold(darkTheme = false) { StatItemStates() }
}

@Preview(name = "StatItem · 深色", showBackground = true, widthDp = 411, heightDp = 380)
@Composable
private fun StatItemDarkPreview() {
    PreviewScaffold(darkTheme = true) { StatItemStates() }
}

// ---------------------------------------------------------------------------
// StarRating（UI-DESIGN-SPEC 5.3：0/1/2/3 星与口径标签）
// ---------------------------------------------------------------------------

@Composable
private fun StarRatingStates() {
    PreviewLabel(text = "有效贡献：0 / 1 / 2 / 3 星")
    StarRating(stars = 0, label = "有效贡献")
    StarRating(stars = 1, label = "有效贡献")
    StarRating(stars = 2, label = "有效贡献")
    StarRating(stars = 3, label = "有效贡献")
    PreviewLabel(text = "原始攻击星数必须单独标注口径")
    StarRating(stars = 2, label = "原始攻击星数")
    StarRating(stars = 3, label = "原始攻击星数", showCount = false)
}

@Preview(name = "StarRating · 浅色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun StarRatingLightPreview() {
    PreviewScaffold(darkTheme = false) { StarRatingStates() }
}

@Preview(name = "StarRating · 深色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun StarRatingDarkPreview() {
    PreviewScaffold(darkTheme = true) { StarRatingStates() }
}

// ---------------------------------------------------------------------------
// LoadingState（UI-DESIGN-SPEC 9 Loading：页面级 / 列表内联）
// ---------------------------------------------------------------------------

@Composable
private fun LoadingStateStates() {
    PreviewLabel(text = "页面级：垂直排列")
    LoadingState(message = "正在读取战报…")
    PreviewLabel(text = "列表内联：紧凑水平排列")
    LoadingState(message = "正在保存…", compact = true)
}

@Preview(name = "LoadingState · 浅色", showBackground = true, widthDp = 411, heightDp = 240)
@Composable
private fun LoadingStateLightPreview() {
    PreviewScaffold(darkTheme = false) { LoadingStateStates() }
}

@Preview(name = "LoadingState · 深色", showBackground = true, widthDp = 411, heightDp = 240)
@Composable
private fun LoadingStateDarkPreview() {
    PreviewScaffold(darkTheme = true) { LoadingStateStates() }
}

// ---------------------------------------------------------------------------
// EmptyState（UI-DESIGN-SPEC 9 Empty：有 / 无动作）
// ---------------------------------------------------------------------------

@Composable
private fun EmptyStateWithActionSample() {
    EmptyState(
        title = "还没有战报",
        description = "导入第一场战报后，这里会显示列表与统计。",
        icon = Icons.Outlined.DateRange,
        actionLabel = "去导入",
        onAction = {},
    )
}

@Composable
private fun EmptyStateWithoutActionSample() {
    EmptyState(
        title = "本月没有该类型的战报",
        description = "本月只有联赛战报，切换到联赛即可查看。",
        icon = Icons.Outlined.Info,
    )
}

@Preview(name = "EmptyState · 有动作 · 浅色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun EmptyStateWithActionLightPreview() {
    PreviewScaffold(darkTheme = false) { EmptyStateWithActionSample() }
}

@Preview(name = "EmptyState · 有动作 · 深色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun EmptyStateWithActionDarkPreview() {
    PreviewScaffold(darkTheme = true) { EmptyStateWithActionSample() }
}

@Preview(name = "EmptyState · 无动作 · 浅色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun EmptyStateWithoutActionLightPreview() {
    PreviewScaffold(darkTheme = false) { EmptyStateWithoutActionSample() }
}

@Preview(name = "EmptyState · 无动作 · 深色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun EmptyStateWithoutActionDarkPreview() {
    PreviewScaffold(darkTheme = true) { EmptyStateWithoutActionSample() }
}

// ---------------------------------------------------------------------------
// ErrorState（UI-DESIGN-SPEC 9 Error：有 / 无重试）
// ---------------------------------------------------------------------------

@Composable
private fun ErrorStateWithRetrySample() {
    ErrorState(
        title = "导入失败",
        message = "备份文件缺少 events.csv，无法导入；请检查 ZIP 是否完整。",
        retryLabel = "重新选择文件",
        onRetry = {},
    )
}

@Composable
private fun ErrorStateWithoutRetrySample() {
    ErrorState(
        title = "读取失败",
        message = "存储空间不足，无法读取备份文件。",
    )
}

@Preview(name = "ErrorState · 有重试 · 浅色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun ErrorStateWithRetryLightPreview() {
    PreviewScaffold(darkTheme = false) { ErrorStateWithRetrySample() }
}

@Preview(name = "ErrorState · 有重试 · 深色", showBackground = true, widthDp = 411, heightDp = 340)
@Composable
private fun ErrorStateWithRetryDarkPreview() {
    PreviewScaffold(darkTheme = true) { ErrorStateWithRetrySample() }
}

@Preview(name = "ErrorState · 无重试 · 浅色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun ErrorStateWithoutRetryLightPreview() {
    PreviewScaffold(darkTheme = false) { ErrorStateWithoutRetrySample() }
}

@Preview(name = "ErrorState · 无重试 · 深色", showBackground = true, widthDp = 411, heightDp = 300)
@Composable
private fun ErrorStateWithoutRetryDarkPreview() {
    PreviewScaffold(darkTheme = true) { ErrorStateWithoutRetrySample() }
}

// ---------------------------------------------------------------------------
// ConfirmDialog（UI-DESIGN-SPEC 9 Destructive / 10.4 危险操作）
// ---------------------------------------------------------------------------

@Composable
private fun ConfirmDialogNormalSample() {
    ConfirmDialog(
        title = "保存这份战报？",
        message = "保存后可在战报列表中查看，并支持删除后 5 秒内撤销。",
        confirmLabel = "保存",
        onConfirm = {},
        onDismiss = {},
    )
}

@Composable
private fun ConfirmDialogDestructiveSample() {
    ConfirmDialog(
        title = "删除这场战报？",
        message = "将删除 2 名成员记录与 3 次进攻，可在 5 秒内撤销。",
        confirmLabel = "删除",
        onConfirm = {},
        onDismiss = {},
        destructive = true,
    )
}

@Preview(name = "ConfirmDialog · 普通 · 浅色", showBackground = true, widthDp = 411, heightDp = 320)
@Composable
private fun ConfirmDialogNormalLightPreview() {
    CocWarPreviewTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ConfirmDialogNormalSample()
        }
    }
}

@Preview(name = "ConfirmDialog · 普通 · 深色", showBackground = true, widthDp = 411, heightDp = 320)
@Composable
private fun ConfirmDialogNormalDarkPreview() {
    CocWarPreviewTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ConfirmDialogNormalSample()
        }
    }
}

@Preview(name = "ConfirmDialog · 破坏性 · 浅色", showBackground = true, widthDp = 411, heightDp = 320)
@Composable
private fun ConfirmDialogDestructiveLightPreview() {
    CocWarPreviewTheme(darkTheme = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ConfirmDialogDestructiveSample()
        }
    }
}

@Preview(name = "ConfirmDialog · 破坏性 · 深色", showBackground = true, widthDp = 411, heightDp = 320)
@Composable
private fun ConfirmDialogDestructiveDarkPreview() {
    CocWarPreviewTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ConfirmDialogDestructiveSample()
        }
    }
}

/** 供 Gallery 复用的样张（不额外套 Preview 容器）。 */
@Composable
internal fun GalleryStatItems() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
    ) {
        StatItem(label = "总星数", value = "87", unit = "星", caption = "有效贡献")
        StatItem(label = "三星率", value = "62.5", unit = "%", tone = StatTone.Positive)
    }
}

/** 供 Gallery 复用：星数样张（有效贡献 + 原始攻击星数两种口径）。 */
@Composable
internal fun GalleryStarRatings() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
    ) {
        StarRating(stars = 2, label = "有效贡献")
        StarRating(stars = 3, label = "原始攻击星数")
    }
}

/** 供 Gallery 复用：空/错误/加载三种状态样张。 */
@Composable
internal fun GalleryStateSamples() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x3),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LoadingState(message = "正在读取战报…", compact = true)
        EmptyState(
            title = "本月没有该类型的战报",
            description = "本月只有联赛战报，切换到联赛即可查看。",
        )
        ErrorState(
            message = "备份文件缺少 events.csv，无法导入。",
            onRetry = {},
        )
    }
}

/** Gallery 的圆形头像占位说明与弹层预览不使用硬编码尺寸；此处仅提供示例文案。 */
@Composable
internal fun GalleryConfirmDialog(showDialog: Boolean) {
    if (showDialog) {
        ConfirmDialog(
            title = "删除这场战报？",
            message = "将删除 2 名成员记录与 3 次进攻，可在 5 秒内撤销。",
            confirmLabel = "删除",
            onConfirm = {},
            onDismiss = {},
            destructive = true,
        )
    }
}
