package com.cocwar.next.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 固定底部审阅操作栏：次要在左、主操作在右，上面只放一条会影响决定的提示。
 * 不使用 FloatingActionButton / 悬浮层，避免遮挡最后一行。
 */
@Composable
fun ReviewBottomBar(
    backText: String,
    primaryText: String,
    primaryEnabled: Boolean,
    loading: Boolean,
    note: String,
    onBack: () -> Unit,
    onPrimary: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
) {
    val spacing = LocalSpacing.current
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surface) {
        Column(
            // 白面一直铺到手势区下方，否则栏底会露出一条页面底色，像浮在页面上。
            modifier = Modifier.navigationBarsPadding(),
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(
                modifier = Modifier.padding(
                    horizontal = spacing.x4,
                    vertical = spacing.x3,
                ),
            ) {
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalCocWarColors.current.error,
                    )
                    Spacer(modifier = Modifier.height(spacing.x1))
                }
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalCocWarColors.current.textTertiary,
                )
                Spacer(modifier = Modifier.height(spacing.x2))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                ) {
                    SecondaryButton(
                        text = backText,
                        onClick = onBack,
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    )
                    PrimaryButton(
                        text = primaryText,
                        onClick = onPrimary,
                        modifier = Modifier.weight(1.4f),
                        enabled = primaryEnabled && !loading,
                        loading = loading,
                    )
                }
            }
        }
    }
}
