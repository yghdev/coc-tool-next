package com.cocwar.next.core.ui.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 组件总览（Gallery）Preview（UI-DESIGN-SPEC 14.4 / 12 响应式）。
 *
 * 按纵向排列全部 11 个公共组件，用于：
 * - 快速检查浅色/深色两套主题下 11 个组件的层级、密度与状态语义；
 * - 用 320dp（小屏）/ 411dp（普通）/ 800dp（大屏）三种宽度检查**不横向溢出**。
 *
 * 容器可纵向滚动，因此小屏/大屏都不需要压缩组件；组件宽度统一由父级约束决定，
 * 不由 Preview 强制拉伸（说明见各组件 KDoc）。ConfirmDialog 是弹层组件，
 * 在 Gallery 中以「实际弹出」的形式预览，因此会在总览之上显示一个 Dialog。
 */
@Composable
internal fun ComponentGallery(
    darkTheme: Boolean,
    showDialog: Boolean = true,
) {
    PreviewScaffold(darkTheme = darkTheme) {
        PreviewLabel(text = "1. AppTopBar")
        GalleryAppTopBar()

        PreviewLabel(text = "2. SectionHeader")
        SectionHeader(
            title = "本月概况",
            subtitle = "2026年11月 · 已录 3 / 7 场",
            action = {
                TextButton(onClick = {}) {
                    Text(text = "查看全部")
                }
            },
        )

        PreviewLabel(text = "3. StatItem")
        GalleryStatItems()

        PreviewLabel(text = "4. StarRating")
        GalleryStarRatings()

        PreviewLabel(text = "5. StatusChip（6 种 tone）")
        GalleryStatusChips()

        PreviewLabel(text = "6. PrimaryButton / 7. SecondaryButton")
        GalleryButtons()

        PreviewLabel(text = "8. LoadingState / 9. EmptyState / 10. ErrorState")
        GalleryStateSamples()

        PreviewLabel(text = "11. ConfirmDialog")
        Text(
            text = "危险操作确认弹层（见浮层）",
            style = MaterialTheme.typography.bodySmall,
        )
        GalleryConfirmDialog(showDialog = showDialog)
    }
}

@Composable
private fun GalleryStatusChips() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
    ) {
        PreviewRow {
            StatusChip(label = "未开始", tone = StatusTone.Neutral)
            StatusChip(label = "已确认", tone = StatusTone.Positive)
            StatusChip(label = "待确认", tone = StatusTone.Warning)
        }
        PreviewRow {
            StatusChip(label = "校验失败", tone = StatusTone.Danger)
            StatusChip(label = "自动匹配", tone = StatusTone.Info)
            StatusChip(label = "本月", tone = StatusTone.Selected)
        }
    }
}

@Preview(name = "Gallery · 浅色 411dp", showBackground = true, widthDp = 411, heightDp = 1400)
@Composable
private fun ComponentGalleryLightPreview() {
    ComponentGallery(darkTheme = false)
}

@Preview(name = "Gallery · 深色 411dp", showBackground = true, widthDp = 411, heightDp = 1400)
@Composable
private fun ComponentGalleryDarkPreview() {
    ComponentGallery(darkTheme = true)
}

@Preview(name = "Gallery · 320dp 小屏", showBackground = true, widthDp = 320, heightDp = 1400)
@Composable
private fun ComponentGallerySmallWidthPreview() {
    ComponentGallery(darkTheme = false)
}

@Preview(name = "Gallery · 411dp 普通", showBackground = true, widthDp = 411, heightDp = 1400)
@Composable
private fun ComponentGalleryNormalWidthPreview() {
    ComponentGallery(darkTheme = false)
}

@Preview(name = "Gallery · 800dp 大屏", showBackground = true, widthDp = 800, heightDp = 1400)
@Composable
private fun ComponentGalleryLargeWidthPreview() {
    ComponentGallery(darkTheme = false)
}
