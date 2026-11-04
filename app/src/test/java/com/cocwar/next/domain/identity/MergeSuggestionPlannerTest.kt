package com.cocwar.next.domain.identity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 合并建议（PRD FR-6.10）：相似度阈值 ≥ 0.8、从未同场、memberId 去重与稳定排序。
 */
class MergeSuggestionPlannerTest {

    private val eps = 1e-12

    @Test
    fun `空列表没有建议`() {
        assertTrue(MergeSuggestionPlanner.suggest(emptyList()).isEmpty())
    }

    @Test
    fun `只有一个身份时没有建议`() {
        val histories = listOf(history(identityMember(1, "余味"), setOf("e1")))

        assertTrue(MergeSuggestionPlanner.suggest(histories).isEmpty())
    }

    @Test
    fun `归一化后名字相同且无同场时建议合并`() {
        val histories = listOf(
            history(identityMember(1, "Alpha"), setOf("e1")),
            history(identityMember(2, "  alpha  "), setOf("e2")),
        )

        val suggestion = MergeSuggestionPlanner.suggest(histories).single()
        assertEquals(1.0, suggestion.similarity, eps)
        assertEquals(1L, suggestion.first.id)
        assertEquals(2L, suggestion.second.id)
    }

    @Test
    fun `有同场交集时不建议`() {
        val histories = listOf(
            history(identityMember(1, "Alpha"), setOf("e1", "e2")),
            history(identityMember(2, "Alpha"), setOf("e2", "e3")),
        )

        assertTrue(MergeSuggestionPlanner.suggest(histories).isEmpty())
    }

    @Test
    fun `部分场次重叠同样不建议`() {
        val histories = listOf(
            history(identityMember(1, "战士甲"), setOf("e1", "e2", "e3")),
            history(identityMember(2, "战士甲"), setOf("e3")),
        )

        assertTrue(MergeSuggestionPlanner.suggest(histories).isEmpty())
    }

    @Test
    fun `双方都没有参战记录时允许建议`() {
        val histories = listOf(
            history(identityMember(1, "Alpha"), emptySet()),
            history(identityMember(2, "Alpha"), emptySet()),
        )

        assertEquals(1, MergeSuggestionPlanner.suggest(histories).size)
    }

    @Test
    fun `相似度低于阈值不建议`() {
        val histories = listOf(
            history(identityMember(1, "abcd"), setOf("e1")),
            history(identityMember(2, "abXY"), setOf("e2")),
        )

        // 归一化后长度 4、编辑距离 2 ⇒ 相似度 0.5 < 0.8。
        assertTrue(MergeSuggestionPlanner.suggest(histories).isEmpty())
    }

    @Test
    fun `相似度恰好等于0点8时建议合并`() {
        val histories = listOf(
            history(identityMember(1, "abcde"), setOf("e1")),
            history(identityMember(2, "abcdX"), setOf("e2")),
        )

        // 长度 5、编辑距离 1 ⇒ 相似度 1 − 1/5 = 0.8；阈值语义是「≥」。
        val suggestion = MergeSuggestionPlanner.suggest(histories).single()
        assertEquals(0.8, suggestion.similarity, eps)
    }

    @Test
    fun `阈值调高到0点81时排除0点8的组合`() {
        val histories = listOf(
            history(identityMember(1, "abcde"), setOf("e1")),
            history(identityMember(2, "abcdX"), setOf("e2")),
        )

        assertTrue(MergeSuggestionPlanner.suggest(histories, threshold = 0.81).isEmpty())
    }

    @Test
    fun `阈值调低到0点79时包含0点8的组合`() {
        val histories = listOf(
            history(identityMember(1, "abcde"), setOf("e1")),
            history(identityMember(2, "abcdX"), setOf("e2")),
        )

        assertEquals(1, MergeSuggestionPlanner.suggest(histories, threshold = 0.79).size)
    }

    @Test
    fun `阈值0点7排除0点7以下`() {
        val histories = listOf(
            history(identityMember(1, "abcdefghij"), setOf("e1")),
            history(identityMember(2, "abcdexxxij"), setOf("e2")),
        )

        // 长度 10、编辑距离 3 ⇒ 0.7；≥ 0.7 应保留，0.71 应排除。
        assertEquals(1, MergeSuggestionPlanner.suggest(histories, threshold = 0.7).size)
        assertTrue(MergeSuggestionPlanner.suggest(histories, threshold = 0.71).isEmpty())
    }

    @Test
    fun `同一memberId的重复历史被去重 不会自己和自己合并`() {
        val member1 = identityMember(1, "Alpha")
        val histories = listOf(
            history(member1, setOf("e1")),
            history(member1, setOf("e2")),
            history(identityMember(2, "Alpha"), setOf("e3")),
        )

        val suggestions = MergeSuggestionPlanner.suggest(histories)

        assertEquals(1, suggestions.size)
        assertEquals(1L, suggestions.single().first.id)
        assertEquals(2L, suggestions.single().second.id)
    }

    @Test
    fun `结果按相似度降序再按名字升序`() {
        val histories = listOf(
            history(identityMember(3, "Bravo1"), setOf("b1")),
            history(identityMember(1, "Alpha1"), setOf("a1")),
            history(identityMember(5, "Charlie1"), setOf("c1")),
            history(identityMember(4, "Bravo2"), setOf("b2")),
            history(identityMember(2, "Alpha2"), setOf("a2")),
            history(identityMember(6, "Charlie2"), setOf("c2")),
        )

        val suggestions = MergeSuggestionPlanner.suggest(histories)

        // 长度 8 的一对相似度 0.875 最高；0.8333 的两对按名字升序。
        assertEquals(listOf(5L to 6L, 1L to 2L, 3L to 4L), suggestions.map { it.first.id to it.second.id })
        assertTrue(suggestions[0].similarity > suggestions[1].similarity)
    }

    @Test
    fun `成员对统一按memberId小者在前`() {
        val histories = listOf(
            history(identityMember(9, "Alpha"), setOf("e1")),
            history(identityMember(4, "Alpha"), setOf("e2")),
        )

        val suggestion = MergeSuggestionPlanner.suggest(histories).single()
        assertEquals(4L, suggestion.first.id)
        assertEquals(9L, suggestion.second.id)
    }

    @Test
    fun `结果与入参顺序无关`() {
        val histories = listOf(
            history(identityMember(1, "Alpha1"), setOf("a1")),
            history(identityMember(2, "Alpha2"), setOf("a2")),
            history(identityMember(3, "Bravo1"), setOf("b1")),
            history(identityMember(4, "Bravo2"), setOf("b2")),
        )

        val forward = MergeSuggestionPlanner.suggest(histories)
        val backward = MergeSuggestionPlanner.suggest(histories.reversed())

        assertEquals(forward, backward)
    }

    @Test
    fun `不修改入参`() {
        val histories = listOf(
            history(identityMember(1, "Alpha"), setOf("e1")),
            history(identityMember(2, "Alpha"), setOf("e2")),
        )
        val snapshot = histories.toList()

        MergeSuggestionPlanner.suggest(histories)

        assertEquals(snapshot, histories)
    }

    @Test
    fun `阈值越界抛异常`() {
        val histories = listOf(history(identityMember(1, "Alpha")))
        assertThrows(IllegalArgumentException::class.java) {
            MergeSuggestionPlanner.suggest(histories, threshold = -0.01)
        }
        assertThrows(IllegalArgumentException::class.java) {
            MergeSuggestionPlanner.suggest(histories, threshold = 1.01)
        }
    }

    @Test
    fun `不相似的名字不产生建议`() {
        val histories = listOf(
            history(identityMember(1, "余味1"), setOf("e1")),
            history(identityMember(2, "张三"), setOf("e2")),
        )

        assertTrue(MergeSuggestionPlanner.suggest(histories).isEmpty())
    }
}
