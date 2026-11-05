package com.cocwar.next.feature.roster.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 批量更新弹层的「从截图识别（云端）」入口（M4 收尾）。
 *
 * 独立成小组件：按钮/禁用态可在 Robolectric 下单独渲染测试
 * （批量弹层里有多行输入框，光标动画会让整页测试无法 idle）。
 */
@Composable
internal fun CloudRosterCaptureSection(
    onCloudPick: () -> Unit,
    cloudBusy: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        SecondaryButton(
            text = stringResource(R.string.roster_cloud_action),
            onClick = onCloudPick,
            enabled = !cloudBusy,
            fillMaxWidth = true,
        )
        Text(
            text = stringResource(R.string.roster_cloud_hint),
            style = MaterialTheme.typography.bodySmall,
            color = LocalCocWarColors.current.textSecondary,
        )
    }
}
