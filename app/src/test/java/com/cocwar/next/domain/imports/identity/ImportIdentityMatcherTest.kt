package com.cocwar.next.domain.imports.identity

import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨场身份匹配（PRD FR-1.5 / 4.6.3）：三档闸门、同名预选、稳定次序、归一化与去重。
 *
 * 相似度期望值按 PRD FR-1.5 的公式手算：`sim = 1 − d ÷ max(len(a), len(b))`。
 */
class ImportIdentityMatcherTest {

    private fun profile(
        memberId: Long,
        canonicalName: String,
        inRoster: Boolean = true,
        sortOrder: Int? = memberId.toInt(),
    ): MemberCandidateProfile = MemberCandidateProfile(
        memberId = memberId,
        canonicalName = canonicalName,
        inRoster = inRoster,
        sortOrder = sortOrder,
        role = if (inRoster) Role.MEMBER else null,
    )

    private fun matchOne(rawName: String, candidates: List<MemberCandidateProfile>): ImportRowIdentityMatch {
        val matches = ImportIdentityMatcher.match(listOf(rawName), candidates)
        assertEquals(1, matches.size)
        return matches.single()
    }

    // ------------------------------------------------------------------
    // 精确优先：模糊命中不得抢走后面真正的同名身份（回归锁）
    // ------------------------------------------------------------------

    @Test
    fun `模糊行在前也不得抢占后面 exact 行的身份`() {
        // 候选只有「张二」一个身份；CSV 先出现「张二二」（相似度 0.667，模糊档），
        // 再出现「张二」（字面完全相等）。旧实现按行序处理：第一行模糊命中占掉张二，
        // 第二行 exact 无身份可用 → 判成新成员，同一个人被拆成两个身份。
        val matches = ImportIdentityMatcher.match(
            rawNames = listOf("张二二", "张二"),
            candidates = listOf(profile(1, "张二")),
        )

        assertEquals(2, matches.size)
        assertEquals(
            "第二行是字面同名，必须命中既有身份而不是新建",
            1L,
            matches[1].bestSuggestion?.memberId,
        )
        assertEquals(IdentityMatchGate.EXACT_UNIQUE, matches[1].gate)
        assertEquals(
            "第一行模糊行不能再占用已被 exact 锁定的身份",
            null,
            matches[0].bestSuggestion,
        )
        assertEquals(IdentityMatchGate.NO_MATCH, matches[0].gate)
    }

    @Test
    fun `exact 与模糊同时存在时 exact 先分配`() {
        // 两个候选、两行：一行字面同名、一行相近。exact 必须拿到自己的身份。
        val matches = ImportIdentityMatcher.match(
            rawNames = listOf("李四四", "李四"),
            candidates = listOf(profile(1, "李四"), profile(2, "李四四")),
        )

        assertEquals(
            "第二行字面命中「李四」",
            1L,
            matches[1].bestSuggestion?.memberId,
        )
        assertEquals(
            "第一行字面命中「李四四」，不应被当成模糊候选",
            2L,
            matches[0].bestSuggestion?.memberId,
        )
        assertEquals(IdentityMatchGate.EXACT_UNIQUE, matches[0].gate)
        assertEquals(IdentityMatchGate.EXACT_UNIQUE, matches[1].gate)
    }

    // ------------------------------------------------------------------
    // 唯一命中 / 多候选
    // ------------------------------------------------------------------

    @Test
    fun `唯一exact命中 已确认且相似度为1`() {
        val result = matchOne("余味", listOf(profile(1, "余味")))

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, result.gate)
        assertEquals(LinkStatus.CONFIRMED, result.recommendedLinkStatus)
        assertEquals(1L, result.bestSuggestion?.memberId)
        assertEquals(1.0, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
        assertEquals(0, result.alternativeCandidateCount)
    }

    @Test
    fun `exact命中多个同名身份 待确认`() {
        val result = matchOne(
            "余味",
            listOf(profile(1, "余味", sortOrder = 1), profile(2, "余味", sortOrder = 2)),
        )

        assertEquals(IdentityMatchGate.EXACT_AMBIGUOUS, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
        assertEquals("按候选稳定次序预选第一个", 1L, result.bestSuggestion?.memberId)
        assertEquals(1, result.alternativeCandidateCount)
        assertEquals("best 必须排在 suggestions 第一位", result.bestSuggestion, result.suggestions.first())
    }

    @Test
    fun `同名三人 三行依次各自匹配且不重复`() {
        val candidates = listOf(
            profile(30, "余味", sortOrder = 3),
            profile(10, "余味", sortOrder = 1),
            profile(20, "余味", sortOrder = 2),
        )

        val matches = ImportIdentityMatcher.match(listOf("余味", "余味", "余味"), candidates)

        assertEquals(3, matches.size)
        assertEquals("第 k 行取稳定次序第 k 个 exact 候选", listOf(10L, 20L, 30L), matches.map { it.bestSuggestion?.memberId })
        assertTrue(matches.all { it.gate == IdentityMatchGate.EXACT_AMBIGUOUS })
        assertTrue(matches.all { it.recommendedLinkStatus == LinkStatus.PENDING })
        assertEquals("三条记录不得复用同一 memberId", 3, matches.mapNotNull { it.bestSuggestion?.memberId }.toSet().size)
    }

    @Test
    fun `多候选按出现顺序预选第二个`() {
        val candidates = listOf(
            profile(1, "余味", sortOrder = 1),
            profile(2, "余味", sortOrder = 2),
            profile(3, "余味", sortOrder = 3),
        )

        val matches = ImportIdentityMatcher.match(listOf("余味", "余味"), candidates)

        assertEquals(1L, matches[0].bestSuggestion?.memberId)
        assertEquals(2L, matches[1].bestSuggestion?.memberId)
    }

    // ------------------------------------------------------------------
    // 三档闸门（PRD FR-1.5，阈值 0.6 / 0.5 是产品行为）
    // ------------------------------------------------------------------

    @Test
    fun `相似度恰好0点6 走FUZZY_AUTO且待确认`() {
        // sim("abc", "abcde") = 1 − 2/5 = 0.6
        val result = matchOne("abc", listOf(profile(1, "abcde")))

        assertEquals(0.6, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
        assertEquals(IdentityMatchGate.FUZZY_AUTO, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
    }

    @Test
    fun `相似度恰好0点5 走FUZZY_CONFIRM且默认待确认`() {
        // sim("abc", "abcdef") = 1 − 3/6 = 0.5
        val result = matchOne("abc", listOf(profile(1, "abcdef")))

        assertEquals(0.5, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
        assertEquals(IdentityMatchGate.FUZZY_CONFIRM, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
    }

    @Test
    fun `相似度低于0点5 直接当作新成员`() {
        // sim("a", "abcd") = 1 − 3/4 = 0.25
        val result = matchOne("a", listOf(profile(1, "abcd")))

        assertEquals(IdentityMatchGate.NO_MATCH, result.gate)
        assertEquals(LinkStatus.CONFIRMED, result.recommendedLinkStatus)
        assertNull(result.bestSuggestion)
        assertTrue(result.suggestions.isEmpty())
        assertEquals(0, result.alternativeCandidateCount)
    }

    @Test
    fun `无候选 直接当作新成员`() {
        val result = matchOne("张三", emptyList())

        assertEquals(IdentityMatchGate.NO_MATCH, result.gate)
        assertNull(result.bestSuggestion)
        assertEquals(LinkStatus.CONFIRMED, result.recommendedLinkStatus)
    }

    // ------------------------------------------------------------------
    // 并列与稳定次序（PRD FR-1.5 并列处理）
    // ------------------------------------------------------------------

    @Test
    fun `相似度并列 取sortOrder小者并提示另有相近候选`() {
        // 两者 sim 都是 0.75：1 − 1/4
        val candidates = listOf(
            profile(1, "abcf", sortOrder = 5),
            profile(2, "abce", sortOrder = 2),
        )

        val result = matchOne("abcd", candidates)

        assertEquals(2L, result.bestSuggestion?.memberId)
        assertEquals(0.75, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
        assertEquals(1, result.alternativeCandidateCount)
        assertEquals(2, result.suggestions.size)
        assertEquals("并列提示的候选是 sortOrder 较大的那个", 1L, result.suggestions[1].memberId)
    }

    @Test
    fun `相似度与sortOrder都并列 取canonicalName字典序小者`() {
        // sim("ab", "aa") = sim("ab", "ac") = 1 − 1/2 = 0.5
        val candidates = listOf(
            profile(1, "ac", sortOrder = 7),
            profile(2, "aa", sortOrder = 7),
        )

        val result = matchOne("ab", candidates)

        assertEquals(2L, result.bestSuggestion?.memberId)
        assertEquals(0.5, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
    }

    @Test
    fun `相似度并列 在册成员优先于离队成员`() {
        // 两者 sim 都是 0.5，但 id=2 在册
        val candidates = listOf(
            profile(1, "aa", inRoster = false, sortOrder = null),
            profile(2, "ac", inRoster = true, sortOrder = 9),
        )

        val result = matchOne("ab", candidates)

        assertEquals(2L, result.bestSuggestion?.memberId)
        assertEquals(true, result.bestSuggestion?.inRoster)
    }

    @Test
    fun `离队成员唯一命中标记疑似回归并待确认`() {
        val result = matchOne("余味", listOf(profile(1, "余味", inRoster = false, sortOrder = null)))

        assertEquals(IdentityMatchGate.RETURN_SUSPECTED, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
        assertEquals(false, result.bestSuggestion?.inRoster)
    }

    // ------------------------------------------------------------------
    // EXACT 是字面完全相等；归一化只用于相似度（PRD FR-1.5 / 4.6.3）
    // ------------------------------------------------------------------

    @Test
    fun `字面完全相同才是EXACT_UNIQUE`() {
        val result = matchOne("ABC", listOf(profile(1, "ABC")))

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, result.gate)
        assertEquals(LinkStatus.CONFIRMED, result.recommendedLinkStatus)
        assertEquals("字面命中相似度固定为1", 1.0, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
    }

    @Test
    fun `大小写差异不是EXACT 即使归一化相似度为1`() {
        // 不得把 "ABC" 静默自动关联到已有的 "abc"
        val result = matchOne("ABC", listOf(profile(1, "abc")))

        assertEquals(IdentityMatchGate.FUZZY_AUTO, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
        assertEquals(1.0, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
        assertEquals(1L, result.bestSuggestion?.memberId)
    }

    @Test
    fun `全角与内部空格差异不是EXACT 按相似度走FUZZY_AUTO`() {
        val result = matchOne(" Ａ Ｂ c ", listOf(profile(1, "abC")))

        assertEquals(IdentityMatchGate.FUZZY_AUTO, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
        assertEquals(1.0, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
    }

    @Test
    fun `首尾空格差异不是EXACT 按相似度走FUZZY_AUTO`() {
        val result = matchOne("张三 ", listOf(profile(1, "张三")))

        assertEquals(IdentityMatchGate.FUZZY_AUTO, result.gate)
        assertEquals(LinkStatus.PENDING, result.recommendedLinkStatus)
        assertEquals(1.0, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
    }

    @Test
    fun `归一化后按编辑距离计算相似度`() {
        // 原始名全角，归一化后 "abcd" 与 "abce" 距离 1 ⇒ sim 0.75
        val result = matchOne("ＡＢＣＤ", listOf(profile(1, "abce")))

        assertEquals(IdentityMatchGate.FUZZY_AUTO, result.gate)
        assertEquals(0.75, result.bestSuggestion?.similarity ?: -1.0, 1e-9)
    }

    @Test
    fun `空名与空名相似度为1 非空与空为0`() {
        assertEquals(1.0, NameSimilarity.similarity("", ""), 1e-9)
        assertEquals(0.0, NameSimilarity.similarity("", "abc"), 1e-9)
        assertEquals("abc", NameSimilarity.normalize(" Ａ Ｂ c "))
    }

    // ------------------------------------------------------------------
    // 同场不重复分配 memberId
    // ------------------------------------------------------------------

    @Test
    fun `同名两行只有一个候选 第二行不得复用同一身份`() {
        val matches = ImportIdentityMatcher.match(
            listOf("张三", "张三"),
            listOf(profile(1, "张三")),
        )

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, matches[0].gate)
        assertEquals("已用身份不得再分配", IdentityMatchGate.NO_MATCH, matches[1].gate)
        assertNull(matches[1].bestSuggestion)
    }

    @Test
    fun `exact候选用尽后走模糊闸门并跳过已用身份`() {
        // 第二行只能看 id=2；sim("张一", "张二") = 1 − 1/2 = 0.5 ⇒ FUZZY_CONFIRM
        val matches = ImportIdentityMatcher.match(
            listOf("张一", "张一"),
            listOf(profile(1, "张一", sortOrder = 1), profile(2, "张二", sortOrder = 2)),
        )

        assertEquals(1L, matches[0].bestSuggestion?.memberId)
        assertEquals(2L, matches[1].bestSuggestion?.memberId)
        assertEquals(IdentityMatchGate.FUZZY_CONFIRM, matches[1].gate)
        assertEquals(2, matches.mapNotNull { it.bestSuggestion?.memberId }.toSet().size)
    }

    // ------------------------------------------------------------------
    // 输出形状 / 候选去重 / 上限
    // ------------------------------------------------------------------

    @Test
    fun `输出与输入等长同序`() {
        val rawNames = listOf("张三", "李四", "王五", "赵六")
        val matches = ImportIdentityMatcher.match(rawNames, listOf(profile(1, "张三")))

        assertEquals(rawNames.size, matches.size)
        assertEquals(rawNames.indices.toList(), matches.map { it.rowIndex })
        assertEquals(rawNames, matches.map { it.rawName })
    }

    @Test
    fun `空输入返回空列表`() {
        assertTrue(ImportIdentityMatcher.match(emptyList(), listOf(profile(1, "张三"))).isEmpty())
    }

    @Test
    fun `重复候选按memberId去重`() {
        val duplicate = profile(1, "张三")
        val result = matchOne("张三", listOf(duplicate, duplicate))

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, result.gate)
        assertEquals(1, result.suggestions.size)
        assertEquals(0, result.alternativeCandidateCount)
    }

    @Test
    fun `相近候选最多报告9个 suggestions最多10条`() {
        val exact = profile(1, "abcdefghij")
        // 全部与 exact 距离 1（相似度 0.9），且名字互不相同（跳过已用的 j）。
        val variantSuffixes = listOf('a', 'b', 'c', 'd', 'e', 'f', 'g', 'h', 'i', 'k', 'l', 'm')
        val variants = variantSuffixes.mapIndexed { index, suffix ->
            profile((index + 2).toLong(), "abcdefghi$suffix")
        }

        val result = matchOne("abcdefghij", listOf(exact) + variants)

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, result.gate)
        assertEquals(9, result.alternativeCandidateCount)
        assertEquals(10, result.suggestions.size)
        assertEquals(result.bestSuggestion, result.suggestions.first())
    }

    @Test
    fun `有一个相近候选时提示另有1个`() {
        val result = matchOne(
            "abcde",
            listOf(profile(1, "abcde"), profile(2, "abcdf")),
        )

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, result.gate)
        assertEquals(1, result.alternativeCandidateCount)
        assertEquals(2, result.suggestions.size)
        assertNotNull(result.suggestions.first { it.memberId == 2L })
    }
}
