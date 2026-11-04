package com.cocwar.next.domain.rule.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 同场同名编号（PRD 4.6.1，回归锁 RL-15）。
 */
class PlayerNameDisambiguatorTest {

    /** PRD 4.6.1 反例：原始 `余味, 余味, 余味1` ⇒ `余味, 余味2, 余味1`。 */
    @Test
    fun `PRD反例 含真实余味1时不碰撞`() {
        val playerNames = PlayerNameDisambiguator.disambiguate(listOf("余味", "余味", "余味1"))

        assertEquals(listOf("余味", "余味2", "余味1"), playerNames)
        assertEquals("三条展示名必须两两不同", 3, playerNames.toSet().size)
    }

    /** RL-15：三个「余味」⇒ 余味 / 余味1 / 余味2。 */
    @Test
    fun `RL-15 同名三人依次编号`() {
        val playerNames = PlayerNameDisambiguator.disambiguate(listOf("余味", "余味", "余味"))

        assertEquals(listOf("余味", "余味1", "余味2"), playerNames)
        assertEquals(3, playerNames.toSet().size)
    }

    /** 唯一名字原样保留（编号不得改变正常数据）。 */
    @Test
    fun `唯一名字原样保留`() {
        val rawNames = listOf("首领老王", "余味", "张三")

        assertEquals(rawNames, PlayerNameDisambiguator.disambiguate(rawNames))
    }

    /** 只有一个真实「余味1」时不会被回退或改写（PRD 4.6.1 验收第 2 条）。 */
    @Test
    fun `真实余味1单独出现时原样保留`() {
        assertEquals(listOf("余味1"), PlayerNameDisambiguator.disambiguate(listOf("余味1")))
        assertEquals(
            listOf("余味1", "余味"),
            PlayerNameDisambiguator.disambiguate(listOf("余味1", "余味")),
        )
    }

    /** 空列表返回空列表。 */
    @Test
    fun `空列表返回空列表`() {
        assertEquals(emptyList<String>(), PlayerNameDisambiguator.disambiguate(emptyList()))
    }

    /** 结果与入参等长、同序，且原始名（含数字）全部出现在展示名里。 */
    @Test
    fun `结果等长同序且原始名不改写`() {
        val rawNames = listOf("余味", "余味", "余味1", "余味", "张三")

        val playerNames = PlayerNameDisambiguator.disambiguate(rawNames)

        assertEquals(rawNames.size, playerNames.size)
        // 第 1 个「余味」= 原名；第 3 个原始名「余味1」保持原样；第 5 个「张三」保持原样。
        assertEquals("余味", playerNames[0])
        assertEquals("余味1", playerNames[2])
        assertEquals("张三", playerNames[4])
        assertEquals(playerNames.size, playerNames.toSet().size)
    }

    /** 空白原始名违反领域约束（PRD 4.2.3 rawName 非空），直接拒绝。 */
    @Test
    fun `空白原始名抛异常`() {
        assertThrows(IllegalArgumentException::class.java) {
            PlayerNameDisambiguator.disambiguate(listOf("余味", ""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PlayerNameDisambiguator.disambiguate(listOf("   "))
        }
    }
}
