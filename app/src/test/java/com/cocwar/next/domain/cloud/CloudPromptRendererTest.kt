package com.cocwar.next.domain.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云端提示词渲染（M4 云通道）：占位符替换、名单不注入、固定输出契约追加与防重复。
 */
class CloudPromptRendererTest {

    private fun render(
        template: String,
        roster: List<String> = listOf("张三", "李四"),
        imageCount: Int = 2,
        task: CloudPromptTask = CloudPromptTask.WAR_REPORT,
        includeRoster: Boolean = true,
        appendOutputContract: Boolean = false,
    ): String = CloudPromptRenderer.render(
        template = template,
        roster = roster,
        imageCount = imageCount,
        task = task,
        includeRoster = includeRoster,
        appendOutputContract = appendOutputContract,
    )

    @Test
    fun `替换名单与截图张数占位符`() {
        val rendered = render("名单：{{roster}}；共 {{image_count}} 张")

        assertEquals("名单：张三、李四；共 2 张", rendered)
    }

    @Test
    fun `同一占位符出现多次全部替换`() {
        val rendered = render("{{roster}} / {{image_count}} / {{roster}} / {{image_count}}")

        assertEquals("张三、李四 / 2 / 张三、李四 / 2", rendered)
    }

    @Test
    fun `不注入名单时替换为未注入文案`() {
        val rendered = render("名单：{{roster}}", includeRoster = false)

        assertEquals("名单：${CloudPromptRenderer.NO_ROSTER_PLACEHOLDER}", rendered)
        assertFalse(rendered.contains("张三"))
    }

    @Test
    fun `注入开关打开但名单为空时同样给出未注入文案`() {
        val rendered = render("名单：{{roster}}", roster = emptyList(), includeRoster = true)

        assertEquals("名单：${CloudPromptRenderer.NO_ROSTER_PLACEHOLDER}", rendered)
    }

    @Test
    fun `用户模板没有占位符时原样保留`() {
        val template = "请转录截图内容，输出 JSON。"

        assertEquals(template, render(template))
    }

    @Test
    fun `追加战报固定输出契约`() {
        val rendered = render("识别战报", appendOutputContract = true)

        assertTrue(rendered.startsWith("识别战报"))
        assertTrue(rendered.contains(CloudPrompts.WAR_OUTPUT_CONTRACT))
        assertFalse(rendered.contains(CloudPrompts.ROSTER_OUTPUT_CONTRACT))
    }

    @Test
    fun `追加花名册固定输出契约`() {
        val rendered = render(
            "识别花名册",
            task = CloudPromptTask.ROSTER,
            appendOutputContract = true,
        )

        assertTrue(rendered.contains(CloudPrompts.ROSTER_OUTPUT_CONTRACT))
        assertFalse(rendered.contains(CloudPrompts.WAR_OUTPUT_CONTRACT))
    }

    @Test
    fun `关闭追加时不出现固定契约`() {
        val rendered = render("识别战报", appendOutputContract = false)

        assertFalse(rendered.contains(CloudPrompts.WAR_OUTPUT_CONTRACT))
    }

    @Test
    fun `模板里已有同一契约时不重复追加`() {
        val template = "识别战报\n\n${CloudPrompts.WAR_OUTPUT_CONTRACT}"

        val rendered = render(template, appendOutputContract = true)

        assertEquals(1, rendered.split(CloudPrompts.WAR_OUTPUT_CONTRACT).size - 1)
    }

    @Test
    fun `默认模板占位符可被正确替换`() {
        val rendered = render(
            CloudPrompts.DEFAULT_WAR_PROMPT,
            roster = listOf("甲"),
            imageCount = 3,
            appendOutputContract = true,
        )

        assertTrue(rendered.contains("甲"))
        assertTrue(rendered.contains("3 张连续滚动截图"))
        assertFalse(rendered.contains(CloudPrompts.PLACEHOLDER_ROSTER))
        assertFalse(rendered.contains(CloudPrompts.PLACEHOLDER_IMAGE_COUNT))
        assertTrue(rendered.contains(CloudPrompts.WAR_OUTPUT_CONTRACT))
    }

    @Test
    fun `图片张数为0允许 负数拒绝`() {
        assertTrue(render("共 {{image_count}} 张", imageCount = 0).contains("共 0 张"))
        assertThrows(IllegalArgumentException::class.java) {
            render("共 {{image_count}} 张", imageCount = -1)
        }
    }

    @Test
    fun `名单按顿号连接且保持输入顺序`() {
        val rendered = render("{{roster}}", roster = listOf("乙", "甲", "丙"))

        assertEquals("乙、甲、丙", rendered)
    }
}
