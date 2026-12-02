package cococr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RowJsonTest {

    @Test
    fun parsesCodeFencedStringJson() {
        val text = """
            ```json
            {"rank":"3","clan_badge":"453","name":"余味1","role":"长老",
             "a1_used":"true","a1_target":"12","a1_pct":"100%","a1_stars":"3",
             "a2_used":"true","a2_target":"7","a2_pct":"88","a2_stars":"2","total":"5"}
            ```
        """.trimIndent()
        val row = RowJson.parse(text, 9)
        assertEquals(3, row.rank)
        assertEquals("余味1", row.name)
        assertEquals(100, row.a1p)
        assertEquals("12", row.a1t)
        assertEquals(88, row.a2p)
        assertEquals("7", row.a2t)
        assertEquals(2, row.labels)
    }

    @Test
    fun parsesUnusedAttackAsZero() {
        val row = RowJson.parse(
            """{"rank":"2","name":"A","a1_used":false,"a2_used":true,"a2_pct":"88%","a2_target":"12"}""",
            7,
        )
        assertEquals(2, row.rank)
        assertTrue(row.a1u)
        assertEquals(0, row.a1p)
        assertEquals("", row.a1t)
        assertEquals(88, row.a2p)
        assertEquals("12", row.a2t)
        assertEquals(1, row.labels)
    }

    @Test
    fun invalidJsonKeepsFallbackRank() {
        val row = RowJson.parse("not a json response", 5)
        assertEquals(5, row.rank)
        assertTrue(row.issues.contains("ROW_JSON_FAIL"))
    }

    @Test
    fun nullFieldsBecomeEmpty() {
        val row = RowJson.parse(
            """{"rank":null,"name":null,"a1_used":true,"a1_target":null,"a1_pct":null,"a2_used":true,"a2_pct":null}""",
            4,
        )
        assertEquals(4, row.rank)
        assertEquals("", row.name)
        assertEquals(null, row.a1p)
        assertTrue(row.issues.contains("MISSING_PCT_A1"))
    }

    @Test
    fun totalStarsBecomeRowStars() {
        val row = RowJson.parse("""{"rank":"3","name":"A","total":"5"}""", 3)
        assertEquals(5, row.stars, "模型读出的总星数直接落到 stars")
        assertEquals(5, row.starsText)
        assertTrue(!row.issues.contains("MISSING_STARS"))
    }

    @Test
    fun missingTotalStarsStayUnknown() {
        val row = RowJson.parse("""{"rank":"4","name":"B"}""", 4)
        assertEquals(-1, row.stars, "读不到就留 -1，绝不回退行号或本地推算")
        assertEquals(null, row.starsText)
        assertTrue(row.issues.contains("MISSING_STARS"))
    }

    @Test
    fun outOfRangeTotalStarsIsRejected() {
        val row = RowJson.parse("""{"rank":"5","name":"C","total":"9"}""", 5)
        assertEquals(-1, row.stars)
        assertTrue(row.issues.contains("MISSING_STARS"))
    }
}

