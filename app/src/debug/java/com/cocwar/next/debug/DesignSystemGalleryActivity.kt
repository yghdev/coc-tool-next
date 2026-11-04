package com.cocwar.next.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.ConfirmDialog
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.components.PrimaryButton
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.components.StarRating
import com.cocwar.next.core.ui.components.StatItem
import com.cocwar.next.core.ui.components.StatTone
import com.cocwar.next.core.ui.components.StatusChip
import com.cocwar.next.core.ui.components.StatusTone
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 设计系统画廊（仅 debug 构建）。
 *
 * 用途：在真机上快速检查 11 个公共组件的浅色/深色表现，避免每次开 Android Studio Preview；
 * 不承载任何业务功能、不访问数据库、不进入 release。
 */
class DesignSystemGalleryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            var darkTheme by remember { mutableStateOf(false) }
            var showDialog by remember { mutableStateOf(false) }
            CocWarToolTheme(darkTheme = darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        AppTopBar(title = "Design System Gallery")
                        GalleryThemeToggle(
                            darkTheme = darkTheme,
                            onThemeChange = { darkTheme = it },
                            onOpenDialog = { showDialog = true },
                        )
                        GalleryContent(modifier = Modifier.weight(1f))
                    }
                    if (showDialog) {
                        ConfirmDialog(
                            title = "删除这场战报？",
                            message = "删除后可在 5 秒内撤销；历史成员身份与在册记录会保留。",
                            confirmLabel = "删除",
                            destructive = true,
                            onConfirm = { showDialog = false },
                            onDismiss = { showDialog = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryThemeToggle(
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
    onOpenDialog: () -> Unit,
) {
    val spacing = LocalSpacing.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.x4, vertical = spacing.x2),
        horizontalArrangement = Arrangement.spacedBy(spacing.x2),
    ) {
        SecondaryButton(
            text = if (darkTheme) "切换浅色" else "切换深色",
            onClick = { onThemeChange(!darkTheme) },
        )
        SecondaryButton(text = "打开确认弹层", onClick = onOpenDialog)
    }
}

@Composable
private fun GalleryContent(modifier: Modifier = Modifier) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(spacing.x4),
        verticalArrangement = Arrangement.spacedBy(spacing.x5),
    ) {
        SectionHeader(
            title = "统计与状态",
            subtitle = "11 个公共组件的真机自检",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x6)) {
            StatItem(label = "总星数", value = "18", unit = "★", caption = "有效贡献", emphasis = true)
            StatItem(label = "出刀人数", value = "29", unit = "/ 40", tone = StatTone.Positive)
            StatItem(label = "空刀", value = "11", tone = StatTone.Warning)
        }
        Column(verticalArrangement = Arrangement.spacedBy(spacing.x2)) {
            StarRating(stars = 3, label = "有效贡献")
            StarRating(stars = 2, label = "原始攻击星数")
            StarRating(stars = 0, label = "未出刀")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            StatusChip(label = "已确认", tone = StatusTone.Positive)
            StatusChip(label = "待确认", tone = StatusTone.Warning)
            StatusChip(label = "校验失败", tone = StatusTone.Danger)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            StatusChip(label = "自动匹配", tone = StatusTone.Info)
            StatusChip(label = "本月", tone = StatusTone.Selected)
            StatusChip(label = "未开始", tone = StatusTone.Neutral)
        }
        PrimaryButton(text = "保存战报", onClick = {}, fillMaxWidth = true)
        Row(horizontalArrangement = Arrangement.spacedBy(spacing.x2)) {
            SecondaryButton(text = "取消", onClick = {})
            SecondaryButton(text = "导出备份", onClick = {})
        }
        LoadingState()
        EmptyState(
            title = "还没有战报",
            description = "导入第一份战报后，这里会显示真实统计。",
            icon = Icons.Outlined.Info,
            actionLabel = "去导入",
            onAction = {},
        )
        ErrorState(
            message = "备份文件缺少 events.csv，无法导入。",
            icon = Icons.Outlined.Delete,
            onRetry = {},
        )
    }
}
