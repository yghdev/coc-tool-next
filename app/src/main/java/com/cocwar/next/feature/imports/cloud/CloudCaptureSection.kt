package com.cocwar.next.feature.imports.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SecondaryButton
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 导入页的「从截图识别（云端）」入口（M4）。
 *
 * 独立成小组件的原因：按钮与隐私提示需要浅/深色 + 禁用态渲染测试，
 * 而输入面板里的多行文本框在 Robolectric 下会因光标闪烁动画无法 idle。
 *
 * 文案明确提示「需要先在设置里配置」：这是唯一会把截图发到网络的通道，不能静默出现。
 */
@Composable
internal fun CloudCaptureSection(
    onCloudImport: () -> Unit,
    cloudBusy: Boolean,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing.x1),
    ) {
        SecondaryButton(
            text = stringResource(R.string.imports_cloud_action),
            onClick = onCloudImport,
            enabled = !cloudBusy,
            fillMaxWidth = true,
        )
        Text(
            text = stringResource(R.string.imports_cloud_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
