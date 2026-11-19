package com.cocwar.next.domain.guide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 使用说明内容（PRD FR-12 / FR-12.2）：五组齐全、条目足够、用词符合附录 A、
 * 只写已实现能力，并明确列出已知局限。
 */
class GuideContentTest {

    private val sections = GuideContent.sections

    private fun allTexts(): List<String> = sections.flatMap { section ->
        listOf(section.title) + section.entries.flatMap { entry ->
            when (entry) {
                is GuideEntry.Paragraph -> listOf(entry.text)
                is GuideEntry.Term -> listOf(entry.term, entry.text)
            }
        }
    }

    private fun combinedText(): String = allTexts().joinToString("\n")

    private fun terms(): List<GuideEntry.Term> = sections.flatMap { it.entries }
        .filterIsInstance<GuideEntry.Term>()

    // ---------- 结构完整性 ----------

    @Test
    fun `包含FR12要求的前五个分组且顺序一致`() {
        assertEquals(
            listOf("开始使用", "字段说明", "统计口径", "成员管理", "数据与备份"),
            sections.take(5).map { it.title },
        )
    }

    @Test
    fun `包含独立的已知局限区块`() {
        val limitations = sections.single { it.title == GuideContent.KNOWN_LIMITATIONS_TITLE }

        assertTrue(limitations.entries.isNotEmpty())
        assertEquals(sections.last(), limitations)
    }

    @Test
    fun `总条目数不少于18`() {
        val entryCount = sections.sumOf { it.entries.size }

        assertTrue("条目数 $entryCount 少于 18", entryCount >= 18)
        assertTrue(sections.size >= 2)
    }

    @Test
    fun `区块标题唯一且每个区块非空`() {
        val titles = sections.map { it.title }

        assertEquals(titles.size, titles.distinct().size)
        assertTrue(sections.all { it.entries.isNotEmpty() })
    }

    @Test
    fun `每条内容与词条都非空`() {
        sections.forEach { section ->
            assertTrue(section.title.isNotBlank())
            section.entries.forEach { entry ->
                when (entry) {
                    is GuideEntry.Paragraph -> assertTrue(entry.text.isNotBlank())
                    is GuideEntry.Term -> {
                        assertTrue(entry.term.isNotBlank())
                        assertTrue(entry.text.isNotBlank())
                    }
                }
            }
        }
    }

    @Test
    fun `没有未完成的占位文案`() {
        val text = combinedText()

        // 「空刀占位」是 PRD 的正式术语，不算占位文案；这里只查真正的未完成标记。
        // 标记字符串拆分拼接，避免仓库级 grep 把守卫测试本身误判成遗留标记。
        listOf("TO" + "DO", "TB" + "D", "FIX" + "ME", "待补充", "待填写", "占位符").forEach { marker ->
            assertTrue("使用说明里不应出现占位标记：$marker", !text.contains(marker))
        }
    }

    // ---------- 用词与产品现状 ----------

    @Test
    fun `用词符合附录A 不含被禁用写法`() {
        val text = combinedText()
        val banned = listOf(
            "第 N 轮",
            "月初场",
            "月中场",
            "上半月",
            "下半月",
            "加入时间",
            "对方排名",
            "目标序号",
            "满轮率",
            "得星率",
            "在职",
            "角色",
        )

        banned.forEach { word ->
            assertTrue("使用说明不应出现禁用写法「$word」", !text.contains(word))
        }
    }

    @Test
    fun `不把截图识别写成已支持`() {
        val text = combinedText()

        // v3.4 起 App 内没有任何识别能力：只能粘贴 CSV，或把截图分享给外部 AI。
        listOf("支持本地离线 OCR", "云端识别", "云端 OCR").forEach { wording ->
            assertTrue("使用说明不能暗示 App 内做识别：$wording", !text.contains(wording))
        }
        // 只列**此刻仍未实现**的能力（悬浮球/滚动截屏/截图图库/存储信息都已在 M6 落地）。
        listOf("历史数据迁移").forEach { feature ->
            assertTrue("未实现功能不应出现在使用说明：$feature", !text.contains(feature))
        }
    }

    @Test
    fun `已知局限写清不做截图识别与核对要求`() {
        val text = sections.single { it.title == GuideContent.KNOWN_LIMITATIONS_TITLE }
            .entries.joinToString("\n") {
                when (it) {
                    is GuideEntry.Paragraph -> it.text
                    is GuideEntry.Term -> "${it.term}：${it.text}"
                }
            }

        assertTrue(text.contains("不做截图识别"))
        assertTrue(text.contains("CSV"))
        assertTrue(text.contains("核对"))
        assertTrue(text.contains("待确认"))
    }

    @Test
    fun `开始使用覆盖导入通道与看不清约定`() {
        val text = sections.first { it.title == "开始使用" }.entries.joinToString("\n") {
            when (it) {
                is GuideEntry.Paragraph -> it.text
                is GuideEntry.Term -> it.text
            }
        }

        listOf("导入", "CSV", "剪贴板", "文件", "外部 AI", "-1", "空刀填 0").forEach { keyword ->
            assertTrue("开始使用应提到：$keyword", text.contains(keyword))
        }
    }

    @Test
    fun `字段说明包含PRD列举的词条`() {
        val termNames = terms().map { it.term }

        listOf(
            "序号",
            "对手序号",
            "出刀",
            "空刀",
            "使用进攻",
            "第 N 场",
            "参战 / 总场",
            "星率",
            "有效贡献星数",
            "原始攻击星数",
        ).forEach { expected ->
            assertTrue("字段说明缺少词条「$expected」", termNames.contains(expected))
        }
    }

    @Test
    fun `成员管理包含改名合并批量更新与同名编号规则`() {
        val text = sections.first { it.title == "成员管理" }.entries.joinToString("\n") {
            when (it) {
                is GuideEntry.Paragraph -> it.text
                is GuideEntry.Term -> it.text
            }
        }

        listOf("改名", "合并", "批量更新", "余味", "余味1", "余味2").forEach { keyword ->
            assertTrue("成员管理应提到：$keyword", text.contains(keyword))
        }
    }

    @Test
    fun `数据与备份包含本地存储截图不在备份与14天提醒`() {
        val text = sections.first { it.title == "数据与备份" }.entries.joinToString("\n") {
            when (it) {
                is GuideEntry.Paragraph -> it.text
                is GuideEntry.Term -> it.text
            }
        }

        listOf("Room", "ZIP", "截图原图", "换手机", "14 天").forEach { keyword ->
            assertTrue("数据与备份应提到：$keyword", text.contains(keyword))
        }
    }
}
