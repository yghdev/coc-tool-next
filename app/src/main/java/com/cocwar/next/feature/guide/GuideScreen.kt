package com.cocwar.next.feature.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.SectionCard
import com.cocwar.next.core.ui.components.SectionDivider
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.guide.GuideContent
import com.cocwar.next.domain.guide.GuideEntry
import com.cocwar.next.domain.guide.GuideSection

/**
 * 使用说明页（PRD FR-12 / FR-12.2）：全应用**唯一入口**（设置 → 使用说明）。
 *
 * 纯静态内容：没有 ViewModel、没有异步状态；正文集中在
 * [com.cocwar.next.domain.guide.GuideContent]，本页只负责按区块渲染，
 * 便于校对与避免文案散落在 Composable 里。
 *
 * v2.0 结构：**白卡分节 + 步骤行**——每个区块一张 `SectionCard`，
 * 区块内每条说明是一个带序号徽标的步骤行（行间 1px 分隔线），
 * 不再把长段落堆进一张卡。已知局限额外套一层 warning 色内嵌容器（最多两层）。
 *
 * @param onNavigateBack 返回上一页（导航由 app/ 层注入）
 */
@Composable
fun GuideScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GuideScreenContent(
        sections = GuideContent.sections,
        onNavigateBack = onNavigateBack,
        modifier = modifier,
    )
}

/** 测试用 tag：给 LazyColumn 定位，便于小屏测试滚动到指定区块。 */
internal const val GUIDE_LIST_TEST_TAG: String = "guide_section_list"

/**
 * 无状态内容层：区块列表由调用方传入（生产传 [GuideContent.sections]，
 * 测试可用小 fixture），便于 320dp / 深色等渲染用例稳定断言。
 */
@Composable
internal fun GuideScreenContent(
    sections: List<GuideSection>,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = stringResource(R.string.guide_title),
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .testTag(GUIDE_LIST_TEST_TAG),
            contentPadding = PaddingValues(
                horizontal = horizontalPadding,
                vertical = spacing.x4,
            ),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            items(items = sections, key = { section -> section.title }) { section ->
                GuideSectionCard(section = section)
            }
        }
    }
}

/** 单个区块：一张白卡；「已知局限」用 warning 色内嵌容器高亮，提醒用户先读。 */
@Composable
private fun GuideSectionCard(section: GuideSection) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    val isLimitation = section.title == GuideContent.KNOWN_LIMITATIONS_TITLE

    SectionCard(title = section.title) {
        if (isLimitation) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = shapes.inset,
                color = colors.warningContainer,
                contentColor = colors.onWarningContainer,
            ) {
                Column(
                    modifier = Modifier.padding(spacing.x3),
                    verticalArrangement = Arrangement.spacedBy(spacing.x2),
                ) {
                    section.entries.forEachIndexed { index, entry ->
                        GuideStepRow(
                            index = index + 1,
                            entry = entry,
                            highlight = true,
                        )
                    }
                }
            }
        } else {
            Column {
                section.entries.forEachIndexed { index, entry ->
                    if (index > 0) SectionDivider()
                    GuideStepRow(index = index + 1, entry = entry, highlight = false)
                }
            }
        }
    }
}

/**
 * 一个步骤行：序号徽标 + 正文。
 *
 * - 普通段落：`bodyMedium` + `textSecondary`，宽松可读；
 * - 词条：词条名 `titleSmall`，解释 `bodySmall` + `textTertiary`（三档灰的第二档）。
 *
 * @param highlight 已知局限区块：徽标换成 warning 语义色，正文用 `onWarningContainer`
 */
@Composable
private fun GuideStepRow(
    index: Int,
    entry: GuideEntry,
    highlight: Boolean,
) {
    val colors = LocalCocWarColors.current
    val sizes = LocalCocWarSizes.current
    val spacing = LocalSpacing.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.rowSingleLine)
            .padding(vertical = spacing.x1),
        horizontalArrangement = Arrangement.spacedBy(spacing.x3),
        verticalAlignment = Alignment.Top,
    ) {
        GuideStepBadge(index = index, highlight = highlight)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            when (entry) {
                is GuideEntry.Paragraph -> Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (highlight) colors.onWarningContainer else colors.textSecondary,
                )

                is GuideEntry.Term -> {
                    Text(
                        text = entry.term,
                        style = MaterialTheme.typography.titleSmall,
                        color = if (highlight) colors.onWarningContainer else colors.textPrimary,
                    )
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (highlight) colors.onWarningContainer else colors.textTertiary,
                    )
                }
            }
        }
    }
}

/** 步骤序号徽标：24dp 圆形，普通区块用 accent 容器，已知局限用 warning 容器。 */
@Composable
private fun GuideStepBadge(index: Int, highlight: Boolean) {
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    Box(
        modifier = Modifier
            .size(spacing.x6)
            .background(
                color = if (highlight) colors.onWarningContainer else colors.accentContainer,
                shape = shapes.circle,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = index.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) colors.warningContainer else colors.onAccentContainer,
        )
    }
}
