package com.cocwar.next.core.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.CocWarPreviewTheme
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarMotion
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 一级导航目的地（UI-DESIGN-SPEC v2.4 §6.1）。
 *
 * 枚举顺序 = 槽位顺序：战报 / 统计 /（导入动作）/ 成员 / 设置；
 * 「导入」是中心动作而不是 tab，因此不在枚举里。
 */
enum class AppBottomNavDestination(
    val labelRes: Int,
    @DrawableRes val iconRes: Int,
) {
    WARS(R.string.nav_wars, R.drawable.ic_tab_wars),
    STATS(R.string.nav_stats, R.drawable.ic_tab_stats),
    MEMBERS(R.string.nav_members, R.drawable.ic_tab_members),
    SETTINGS(R.string.nav_settings, R.drawable.ic_tab_settings),
}

/**
 * 5 槽底部导航（UI-DESIGN-SPEC v2.4 §6.1）。
 *
 * 槽位顺序固定：战报 / 统计 / 导入（动作） / 成员 / 设置。
 *
 * - 容器：background 底（与页面底同色）+ 顶部 1px border 分隔线，内容区高 [CocWarSizes.bottomBarHeight]，
 *   底部 navigationBarsPadding 避让手势区；不加阴影/发光/渐变（v2.0 禁止拟态）。
 * - 普通 tab：[CocWarSizes.navIconSize] 图标 + labelSmall（11sp）标签，每项 weight(1f)；
 *   选中 = 44×26dp 浅玉 pill + 墨玉图标/文字 + SemiBold，未选中 = textTertiary + Medium。
 *   selectable + Role.Tab 提供正确的选中语义，标签单行不换行（320dp 下 5 项不溢出）。
 * - 中心「导入」：与其他 tab 完全同形——[CocWarSizes.navIconSize] 图标 + 11sp 标签、无填充底色，
 *   只靠图标语义区分；整块触控 ≥48dp；点击只回调 onImport，不参与选中态。
 *
 * @param selected 当前选中的一级 tab
 * @param onSelect 点击普通 tab 时回调（点击当前 tab 不重复回调）
 * @param onImport 点击中心「导入」时回调
 */
@Composable
fun AppBottomBar(
    selected: AppBottomNavDestination,
    onSelect: (AppBottomNavDestination) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        // 大字号（fontScale > 1.15）时内容区随字号线性增高并封顶 1.3 倍，
        // 否则 11sp 标签放大到 22sp 后 72dp 放不下，「导入」会被裁掉一半（P0 复查项）。
        val fontScale = LocalDensity.current.fontScale.coerceAtMost(1.3f)
        val barHeight = LocalCocWarSizes.current.bottomBarHeight * fontScale
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 页面底色铺到手势区下方，内容整体抬高，避免标签贴住系统手势条。
                .navigationBarsPadding(),
        ) {
            SectionDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight),
                verticalAlignment = Alignment.Bottom,
            ) {
                NavBarTab(AppBottomNavDestination.WARS, selected, onSelect)
                NavBarTab(AppBottomNavDestination.STATS, selected, onSelect)
                ImportAction(onImport = onImport)
                NavBarTab(AppBottomNavDestination.MEMBERS, selected, onSelect)
                NavBarTab(AppBottomNavDestination.SETTINGS, selected, onSelect)
            }
        }
    }
}

/** 普通 tab：图标 + 单行标签；选中态由颜色 + 字重 + 选中语义三重表达。 */
@Composable
private fun RowScope.NavBarTab(
    destination: AppBottomNavDestination,
    selectedDestination: AppBottomNavDestination,
    onSelect: (AppBottomNavDestination) -> Unit,
) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val motion = LocalCocWarMotion.current
    val shapes = LocalCocWarShapes.current
    val colors = LocalCocWarColors.current
    val selected = destination == selectedDestination
    // 选中色 150ms 平滑过渡（spec 10.6 fast 档），字重即时切换。
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.textTertiary,
        animationSpec = tween(durationMillis = motion.fast, easing = motion.enterEasing),
        label = "nav-tab-content-color",
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (selected) colors.accentContainer else Color.Transparent,
        animationSpec = tween(durationMillis = motion.fast, easing = motion.enterEasing),
        label = "nav-tab-indicator",
    )

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = { if (!selected) onSelect(destination) },
            )
            // 底部对齐 + 统一底部留白：5 个标签共享同一基线。
            .padding(bottom = spacing.x2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(
            modifier = Modifier
                .width(sizes.navIndicatorWidth)
                .height(sizes.navIndicatorHeight)
                .clip(shapes.tag)
                .background(indicatorColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(id = destination.iconRes),
                // 标签已表达名称，图标不重复朗读。
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(sizes.navIconSize),
            )
        }
        Spacer(modifier = Modifier.height(spacing.x1))
        Text(
            text = stringResource(destination.labelRes),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 中心「导入」动作：与普通 tab 同形（22dp 图标 + 11sp 标签、无填充底色），
 * 不参与选中态，点击只触发 onImport。
 */
@Composable
private fun RowScope.ImportAction(onImport: () -> Unit) {
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current

    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onImport)
            .padding(bottom = spacing.x2),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        Box(
            modifier = Modifier
                .width(sizes.navIndicatorWidth)
                .height(sizes.navIndicatorHeight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.nav_import_description),
                tint = colors.textTertiary,
                modifier = Modifier.size(sizes.navIconSize),
            )
        }
        Spacer(modifier = Modifier.height(spacing.x1))
        Text(
            text = stringResource(R.string.nav_import),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            // 与未选中的普通 tab 同一档灰：五个槽位视觉重量一致。
            color = colors.textTertiary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Preview(name = "底部导航 · 浅色", showBackground = true, widthDp = 411, heightDp = 90)
@Composable
private fun AppBottomBarLightPreview() {
    CocWarPreviewTheme(darkTheme = false) {
        AppBottomBar(
            selected = AppBottomNavDestination.WARS,
            onSelect = {},
            onImport = {},
        )
    }
}

@Preview(name = "底部导航 · 深色", showBackground = true, widthDp = 411, heightDp = 90)
@Composable
private fun AppBottomBarDarkPreview() {
    CocWarPreviewTheme(darkTheme = true) {
        AppBottomBar(
            selected = AppBottomNavDestination.STATS,
            onSelect = {},
            onImport = {},
        )
    }
}
