package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.rule.roster.RoleNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云端回复解析（PRD FR-7.2 / 7.3）：JSON 提取、Qwen 漏 `{` 修复、逐字段校验、名字容错。
 */
class CloudResponseParserTest {

    private val warJson = """
        {"rows":[
          {"rank":1,"name":"张三","totalStars":6,
           "attacks":[{"destruction":100,"opponentRank":1,"rawStars":3},
                      {"destruction":100,"opponentRank":2,"rawStars":3}]},
          {"rank":2,"name":"李四","totalStars":3,
           "attacks":[{"destruction":100,"opponentRank":3,"rawStars":3}]}
        ]}
    """.trimIndent()

    private fun warRows(content: String): List<CloudWarRow> {
        val result = CloudResponseParser.parseWar(content)
        assertTrue("期望解析成功，实际：$result", result is CloudParseResult.Success)
        return (result as CloudParseResult.Success).value
    }

    private fun warFailure(content: String): String {
        val result = CloudResponseParser.parseWar(content)
        assertTrue("期望解析失败，实际：$result", result is CloudParseResult.Failure)
        return (result as CloudParseResult.Failure).message
    }

    private fun rosterRows(content: String): List<CloudRosterRow> {
        val result = CloudResponseParser.parseRoster(content)
        assertTrue("期望解析成功，实际：$result", result is CloudParseResult.Success)
        return (result as CloudParseResult.Success).value
    }

    // ---------- 正常 JSON ----------

    @Test
    fun `解析正常战报JSON逐字段一致`() {
        val rows = warRows(warJson)

        assertEquals(2, rows.size)
        assertEquals(1, rows[0].rank)
        assertEquals("张三", rows[0].name)
        assertEquals(6, rows[0].totalStars)
        assertEquals(2, rows[0].attacks.size)
        assertEquals(100, rows[0].attacks[0].destruction)
        assertEquals(1, rows[0].attacks[0].opponentRank)
        assertEquals(3, rows[0].attacks[0].rawStars)
        assertEquals(2, rows[0].attacks[1].opponentRank)
        assertEquals("李四", rows[1].name)
    }

    @Test
    fun `行序乱时按rank升序输出`() {
        val json = """
            {"rows":[
              {"rank":2,"name":"乙","totalStars":1,"attacks":[]},
              {"rank":1,"name":"甲","totalStars":2,"attacks":[]}
            ]}
        """.trimIndent()

        assertEquals(listOf(1, 2), warRows(json).map { it.rank })
    }

    @Test
    fun `容忍Markdown围栏与前后解释文字`() {
        val content = "识别结果如下，请核对：\n```json\n$warJson\n```\n以上共 2 行。"

        val rows = warRows(content)

        assertEquals(listOf("张三", "李四"), rows.map { it.name })
    }

    @Test
    fun `容忍直接输出JSON数组`() {
        val json = """[{"rank":1,"name":"甲","totalStars":0,"attacks":[]}]"""

        assertEquals(listOf("甲"), warRows(json).map { it.name })
    }

    // ---------- Qwen 偶发漏 `{` ----------

    @Test
    fun `修复第一行漏掉起始花括号`() {
        val json = """
            {"rows":[ "rank":1,"name":"张三","totalStars":6,
              "attacks":[{"destruction":100,"opponentRank":1,"rawStars":3}]}]}
        """.trimIndent()

        val rows = warRows(json)

        assertEquals(1, rows.size)
        assertEquals("张三", rows.single().name)
        assertEquals(1, rows.single().attacks.single().opponentRank)
    }

    @Test
    fun `修复后续行漏掉起始花括号`() {
        val json = """
            {"rows":[{"rank":1,"name":"甲","totalStars":1,"attacks":[]},
              "rank":2,"name":"乙","totalStars":2,"attacks":[{"destruction":50}]}]}
        """.trimIndent()

        val rows = warRows(json)

        assertEquals(listOf("甲", "乙"), rows.map { it.name })
        assertEquals(50, rows[1].attacks.single().destruction)
    }

    @Test
    fun `修复漏花括号时保留名字里的rank字样`() {
        val json = """
            {"rows":[{"rank":1,"name":"rank","totalStars":0,"attacks":[]},
              "rank":2,"name":"乙","totalStars":0,"attacks":[]}]}
        """.trimIndent()

        assertEquals(listOf("rank", "乙"), warRows(json).map { it.name })
    }

    // ---------- 失败：JSON 本身 ----------

    @Test
    fun `没有JSON时返回可展示失败`() {
        val message = warFailure("模型说：我无法识别这张图片。")

        assertTrue(message.contains("没有找到 JSON"))
    }

    @Test
    fun `JSON语法错误时返回失败而不抛异常`() {
        val message = warFailure("""{"rows":[{"rank":1,"name":"甲"}""")

        assertTrue(message.contains("JSON 解析失败"))
    }

    @Test
    fun `缺少rows数组时返回失败`() {
        val message = warFailure("""{"members":[{"name":"甲","role":"成员"}]}""")

        assertTrue(message.contains("rows"))
    }

    @Test
    fun `rows为空时返回失败`() {
        assertTrue(warFailure("""{"rows":[]}""").contains("rows 为空"))
    }

    // ---------- 失败：逐行校验 ----------

    @Test
    fun `rank越界失败`() {
        assertTrue(warFailure("""{"rows":[{"rank":0,"name":"甲","totalStars":0}]}""").contains("rank 超出"))
        assertTrue(warFailure("""{"rows":[{"rank":101,"name":"甲","totalStars":0}]}""").contains("rank 超出"))
    }

    @Test
    fun `rank重复失败`() {
        val message = warFailure(
            """{"rows":[{"rank":1,"name":"甲","totalStars":0},{"rank":1,"name":"乙","totalStars":0}]}""",
        )

        assertTrue(message.contains("rank 重复"))
    }

    @Test
    fun `名字为空失败`() {
        assertTrue(warFailure("""{"rows":[{"rank":1,"name":"  ","totalStars":0}]}""").contains("name 为空"))
    }

    @Test
    fun `缺少totalStars失败`() {
        assertTrue(warFailure("""{"rows":[{"rank":1,"name":"甲"}]}""").contains("缺少 totalStars"))
    }

    @Test
    fun `totalStars越界失败 负一保留`() {
        assertTrue(
            warFailure("""{"rows":[{"rank":1,"name":"甲","totalStars":7}]}""").contains("totalStars 超出"),
        )
        val rows = warRows("""{"rows":[{"rank":1,"name":"甲","totalStars":-1,"attacks":[]}]}""")
        assertEquals(-1, rows.single().totalStars)
    }

    @Test
    fun `attacks超过两个失败`() {
        val message = warFailure(
            """{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[
                {"destruction":10},{"destruction":20},{"destruction":30}]}]}""",
        )

        assertTrue(message.contains("attacks 超过 2 个"))
    }

    @Test
    fun `缺少attacks时按空列表处理`() {
        assertEquals(emptyList<CloudAttackRow>(), warRows("""{"rows":[{"rank":1,"name":"甲","totalStars":0}]}""").single().attacks)
    }

    @Test
    fun `摧毁率越界失败 负一保留`() {
        assertTrue(
            warFailure("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":101}]}]}""")
                .contains("destruction 超出"),
        )
        val rows = warRows("""{"rows":[{"rank":1,"name":"甲","totalStars":-1,"attacks":[{"destruction":-1}]}]}""")
        assertEquals(-1, rows.single().attacks.single().destruction)
    }

    @Test
    fun `对手序号越界失败 null允许`() {
        assertTrue(
            warFailure("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":0,"opponentRank":0}]}]}""")
                .contains("opponentRank"),
        )
        assertTrue(
            warFailure("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":0,"opponentRank":51}]}]}""")
                .contains("opponentRank"),
        )
        val rows = warRows("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":0,"opponentRank":null}]}]}""")
        assertEquals(null, rows.single().attacks.single().opponentRank)
    }

    @Test
    fun `原始星数越界失败 null允许`() {
        assertTrue(
            warFailure("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":0,"rawStars":4}]}]}""")
                .contains("rawStars"),
        )
        val rows = warRows("""{"rows":[{"rank":1,"name":"甲","totalStars":0,"attacks":[{"destruction":0,"rawStars":null}]}]}""")
        assertEquals(null, rows.single().attacks.single().rawStars)
    }

    // ---------- 名字尾部图标字 ----------

    @Test
    fun `名字末尾的图标误识别字被剥离`() {
        val json = """
            {"rows":[
              {"rank":1,"name":"张三目","totalStars":0,"attacks":[]},
              {"rank":2,"name":"李四自信","totalStars":0,"attacks":[]},
              {"rank":3,"name":"王五用","totalStars":0,"attacks":[]}
            ]}
        """.trimIndent()

        assertEquals(listOf("张三", "李四", "王五"), warRows(json).map { it.name })
    }

    @Test
    fun `整名都是图标字时剥离后为空并失败`() {
        val message = warFailure("""{"rows":[{"rank":1,"name":"目自信用","totalStars":0,"attacks":[]}]}""")

        assertTrue(message.contains("name 为空"))
    }

    @Test
    fun `数字被输出成字符串时仍可解析`() {
        val rows = warRows(
            """{"rows":[{"rank":"1","name":"甲","totalStars":"0","attacks":[{"destruction":"100"}]}]}""",
        )

        assertEquals(1, rows.single().rank)
        assertEquals(100, rows.single().attacks.single().destruction)
    }

    // ---------- 花名册 ----------

    @Test
    fun `解析花名册JSON并按RoleNormalizer归一`() {
        val json = """
            {"members":[
              {"name":"甲","role":"首领"},
              {"name":"乙","role":"coLeader"},
              {"name":"丙","role":"长者"},
              {"name":"丁","role":"看不懂的职位"},
              {"name":"戊"}
            ]}
        """.trimIndent()

        val rows = rosterRows(json)

        assertEquals(listOf("甲", "乙", "丙", "丁", "戊"), rows.map { it.name })
        assertEquals(
            listOf(Role.LEADER, Role.CO_LEADER, Role.ELDER, Role.MEMBER, Role.MEMBER),
            rows.map { it.role },
        )
        assertEquals(Role.ELDER, RoleNormalizer.normalize("长者"))
    }

    @Test
    fun `修复花名册漏掉起始花括号`() {
        val json = """
            {"members":[ "name":"甲","role":"首领" }, {"name":"乙","role":"成员"} ]}
        """.trimIndent()

        assertEquals(listOf("甲", "乙"), rosterRows(json).map { it.name })
    }

    @Test
    fun `花名册缺少members时失败`() {
        val result = CloudResponseParser.parseRoster("""{"rows":[{"rank":1,"name":"甲","totalStars":0}]}""")

        assertTrue(result is CloudParseResult.Failure)
        assertTrue((result as CloudParseResult.Failure).message.contains("members"))
    }

    @Test
    fun `花名册名字为空失败`() {
        val result = CloudResponseParser.parseRoster("""{"members":[{"name":" ","role":"成员"}]}""")

        assertTrue(result is CloudParseResult.Failure)
    }

    @Test
    fun `解析器对异常文本不抛异常`() {
        listOf("", "{}", "[", "null", "\u0000\u0001", "```").forEach { weird ->
            assertTrue(CloudResponseParser.parseWar(weird) is CloudParseResult.Failure)
            assertTrue(CloudResponseParser.parseRoster(weird) is CloudParseResult.Failure)
        }
    }
}
