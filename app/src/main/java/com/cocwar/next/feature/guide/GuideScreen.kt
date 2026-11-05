package com.cocwar.next.feature.guide

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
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
            verticalArrangement = Arrangement.spacedBy(spacing.x5),
        ) {
            items(items = sections, key = { section -> section.title }) { section ->
                GuideSectionBlock(section = section)
            }
        }
    }
}

/** 单个区块：标题 + 条目；「已知局限」用警示容器高亮，提醒用户先读。 */
@Composable
private fun GuideSectionBlock(section: GuideSection) {
    val spacing = LocalSpacing.current
    if (section.title == GuideContent.KNOWN_LIMITATIONS_TITLE) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = LocalCocWarColors.current.warningContainer,
            contentColor = LocalCocWarColors.current.onWarningContainer,
            shape = LocalCocWarShapes.current.card,
        ) {
            Column(
                modifier = Modifier.padding(spacing.x4),
                verticalArrangement = Arrangement.spacedBy(spacing.x3),
            ) {
                SectionHeader(title = section.title)
                section.entries.forEach { entry -> GuideEntryBlock(entry = entry) }
            }
        }
    } else {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(spacing.x3),
        ) {
            SectionHeader(title = section.title)
            section.entries.forEach { entry -> GuideEntryBlock(entry = entry) }
        }
    }
}

/** 一条说明：普通段落，或「词条 + 解释」两段（词条用 titleSmall 强调）。 */
@Composable
private fun GuideEntryBlock(entry: GuideEntry) {
    val spacing = LocalSpacing.current
    when (entry) {
        is GuideEntry.Paragraph -> Text(
            text = entry.text,
            style = MaterialTheme.typography.bodyMedium,
        )

        is GuideEntry.Term -> Column(
            verticalArrangement = Arrangement.spacedBy(spacing.x1),
        ) {
            Text(
                text = entry.term,
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalCocWarColors.current.textSecondary,
            )
        }
    }
}
