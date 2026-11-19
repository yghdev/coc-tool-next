package com.cocwar.next.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cocwar.next.core.ui.theme.CocWarSpacing
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 标准内容卡片（UI-DESIGN-SPEC v2.0 §4.4「卡片不套卡片」）。
 *
 * v2.0 的页面结构是「微灰白底 + 纯白卡 + 1px 淡线」，因此卡片职责被收窄为**一层**
 * 信息分组容器：页面级白卡用它；卡内再分组只允许「间距 + 细分割线」或
 * [InsetContainer] 这种填充容器，**不得再嵌一层 Card**（全项目最多两层）。
 *
 * 与 M3 `Card` 的区别：固定 16dp 圆角、零阴影、1px `outlineVariant` 描边——
 * 大厂式「白卡贴灰底」靠面差与细线区分层级，不靠投影堆叠。
 *
 * @param title 卡内标题（可空；页面级区块标题请用 [SectionHeader]）
 * @param trailing 标题右侧操作区（如「全部」文字按钮）
 * @param contentPadding 内边距，默认 16dp
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shapes = LocalCocWarShapes.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.card,
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(sizes.borderWidth, LocalCocWarColors.current.border),
    ) {
        Column(modifier = Modifier.padding(contentPadding ?: PaddingValues(spacing.x4))) {
            if (title != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    trailing?.invoke()
                }
                Spacer(modifier = Modifier.height(spacing.x3))
            }
            content()
        }
    }
}

/**
 * 卡内 1px 分隔线。
 *
 * 默认拉满可用宽度：**页面级 / 分区级**分割线（操作条上边框、tab 分隔、页头收尾）用它。
 * **列表行之间**传 [inset]：左侧内缩 16dp 与行内容左对齐、右端到容器边缘
 * （UI-DESIGN-SPEC 4.1.1 行间分隔线、7.8「行间 1px 分隔线内缩」）。
 *
 * `SectionCard` 默认 16dp 内边距已经把行与线一起内缩，卡内行间直接用默认版即可；
 * 再叠加 [inset] 会让线比行文字短 16dp，看起来是错位而不是留白。
 *
 * @param inset true = 行间内缩版（左内缩 16dp）；false = 拉满，用于页面级分割线
 */
@Composable
fun SectionDivider(
    modifier: Modifier = Modifier,
    inset: Boolean = false,
) {
    HorizontalDivider(
        modifier = modifier.padding(
            start = rowDividerStartInset(inset, LocalSpacing.current),
        ),
        thickness = LocalCocWarSizes.current.borderWidth,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/**
 * 行间分隔线左侧内缩量：列表行间 = [CocWarSpacing.x4]（16dp，与行内容左对齐），
 * 页面级 / 分区级分割线 = 0（拉满整宽）。抽成纯函数，回归测试直接锁这个值。
 */
internal fun rowDividerStartInset(inset: Boolean, spacing: CocWarSpacing): Dp =
    if (inset) spacing.x4 else 0.dp

/**
 * 卡内二级分组容器（第二层，全项目到此为止）。
 *
 * 用 `surfaceSecondary` 填充 + 12dp 圆角代替「再套一张白卡」，
 * 这样既有分组感，又不会出现卡片套卡片的厚度叠加。
 */
@Composable
fun InsetContainer(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = LocalSpacing.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = LocalCocWarShapes.current.inset,
        color = LocalCocWarColors.current.surfaceSecondary,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(modifier = Modifier.padding(contentPadding ?: PaddingValues(spacing.x3))) {
            content()
        }
    }
}
