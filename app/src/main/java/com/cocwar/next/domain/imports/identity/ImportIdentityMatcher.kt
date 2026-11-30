package com.cocwar.next.domain.imports.identity

import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.imports.MemberSuggestion
import com.cocwar.next.domain.model.LinkStatus

/**
 * 跨场身份匹配（PRD FR-1.5 / 4.6.3）：把 CSV 原始名映射到已有成员身份的建议。
 *
 * 三条硬约束（PRD 4.6.3）：
 * - 启发式匹配**不得静默执行**：只有 `rawName` 与某个 canonicalName **字面完全相等**
 *   （原始字符串相等，不 trim、不归一化）且唯一时才给「已确认」；归一化只用于相似度计算，
 *   因此 `ABC` 不会被静默自动关联到已有的 `abc`（宁可待确认，也不要假装确定）；
 * - 编号不参与判定：`余味1` 与 `余味` 只按字面算相似度，不做后缀加权；
 * - 同一场不得把两行分给同一个 `memberId`（已用则跳过，宁可给新成员）。
 *
 * 候选来源是**全部** Member（含离队，PRD FR-1.5：离队成员可能回归）；稳定次序为
 * 「在册优先 → sortOrder 小 → canonicalName 字典序 → memberId」，相似度降序是主键，
 * 同分再用该稳定次序（PRD FR-1.5 并列处理）。
 *
 * 本对象是纯函数：不查库、不读偏好；候选由 `MemberRepository.getIdentityCandidates()` 提供。
 */
object ImportIdentityMatcher {

    /** 三档闸门阈值是产品行为，不得擅自调整（PRD FR-1.5）。 */
    private const val FUZZY_AUTO_THRESHOLD = 0.6
    private const val FUZZY_CONFIRM_THRESHOLD = 0.5

    /** 「另有 N 个相近候选」最多报告 9 个，避免提示无限长。 */
    private const val MAX_REPORTED_ALTERNATIVES = 9

    /** suggestions 最多返回 10 条（best + 9）。 */
    private const val MAX_SUGGESTIONS = MAX_REPORTED_ALTERNATIVES + 1

    /** 候选稳定次序（PRD FR-1.5）。离队 / 无 sortOrder 排在在册成员之后。 */
    private val CANDIDATE_ORDER: Comparator<MemberCandidateProfile> =
        compareBy<MemberCandidateProfile> { if (it.inRoster) 0 else 1 }
            .thenBy { it.sortOrder ?: Int.MAX_VALUE }
            .thenBy { it.canonicalName }
            .thenBy { it.memberId }

    /**
     * 为每一个原始名产出身份匹配建议（PRD FR-1.5）。
     *
     * - 返回与 [rawNames] **等长同序**；[ImportRowIdentityMatch.rowIndex] 为 0-based 行下标；
     * - `rawNames` 为空返回空列表；`candidates` 为空时每行都是 [IdentityMatchGate.NO_MATCH]；
     * - 同一 [MemberCandidateProfile.memberId] 只会被分配给一场中的一行（不会重复预选）。
     *
     * 预选规则（PRD 4.6.3「按同名出现顺序预选」）：同名第 k 次出现取候选稳定次序里的
     * 第 k 个 exact 候选（exact = 原始字符串完全相等，不归一化）；exact 候选用尽后走
     * 模糊闸门并跳过已用身份；模糊仍 < 0.5 时按新成员处理。
     */
    fun match(
        rawNames: List<String>,
        candidates: List<MemberCandidateProfile>,
    ): List<ImportRowIdentityMatch> {
        val orderedCandidates = candidates
            .sortedWith(CANDIDATE_ORDER)
            .distinctBy { it.memberId }
        val usedMemberIds = HashSet<Long>()
        val occurrenceByName = HashMap<String, Int>()
        val results = arrayOfNulls<ImportRowIdentityMatch>(rawNames.size)

        // 第一趟：只做字面精确匹配（PRD 4.6.3「exact 优先」）。
        //
        // 必须与模糊分两趟：旧实现按行序处理，一行 0.5~0.6 的模糊命中会先占掉某个 memberId，
        // 后面真正的字面同名行就拿不到它，被判成「新成员」——同一个人被拆成两个身份，
        // 统计从此静默分叉。精确匹配是确定性事实，必须无条件优先于启发式猜测。
        rawNames.forEachIndexed { rowIndex, rawName ->
            results[rowIndex] = matchExact(
                rowIndex = rowIndex,
                rawName = rawName,
                orderedCandidates = orderedCandidates,
                usedMemberIds = usedMemberIds,
                occurrenceByName = occurrenceByName,
            )
        }

        // 第二趟：剩下的行才走模糊闸门（此时精确匹配占用的身份已经锁定）。
        return rawNames.mapIndexed { rowIndex, rawName ->
            results[rowIndex] ?: matchFuzzy(
                rowIndex = rowIndex,
                rawName = rawName,
                orderedCandidates = orderedCandidates,
                usedMemberIds = usedMemberIds,
            )
        }
    }

    /** 第一趟：字面精确匹配。命中返回结果，未命中返回 null 交给第二趟。 */
    private fun matchExact(
        rowIndex: Int,
        rawName: String,
        orderedCandidates: List<MemberCandidateProfile>,
        usedMemberIds: MutableSet<Long>,
        occurrenceByName: MutableMap<String, Int>,
    ): ImportRowIdentityMatch? {
        // EXACT 判定是「原始字符串完全相等」（PRD FR-1.5 / 4.6.3 字面命中）：
        // 归一化只用于相似度计算，绝不能把 "ABC" 静默关联到 "abc" 并置 confirmed。
        val exactCandidates = orderedCandidates.filter { it.canonicalName == rawName }

        // 同名第 k 次出现 ⇒ 预选第 k 个 exact 候选（PRD 4.6.3）。
        val occurrence = occurrenceByName.getOrDefault(rawName, 0)
        occurrenceByName[rawName] = occurrence + 1
        val preselected = exactCandidates.getOrNull(occurrence)?.takeIf { it.memberId !in usedMemberIds }

        if (preselected != null) {
            usedMemberIds += preselected.memberId
            val gate = when {
                exactCandidates.size > 1 -> IdentityMatchGate.EXACT_AMBIGUOUS
                !preselected.inRoster -> IdentityMatchGate.RETURN_SUSPECTED
                else -> IdentityMatchGate.EXACT_UNIQUE
            }
            val best = MemberSuggestion(
                memberId = preselected.memberId,
                canonicalName = preselected.canonicalName,
                similarity = 1.0,
                inRoster = preselected.inRoster,
            )
            val others = orderedCandidates
                .filter { it.memberId != preselected.memberId && it.memberId !in usedMemberIds }
                .map { it to NameSimilarity.similarity(rawName, it.canonicalName) }
            return buildMatch(rowIndex, rawName, gate, best, others)
        }
        return null
    }

    /** 第二趟：模糊闸门，只用尚未被本场其他行占用的身份。 */
    private fun matchFuzzy(
        rowIndex: Int,
        rawName: String,
        orderedCandidates: List<MemberCandidateProfile>,
        usedMemberIds: MutableSet<Long>,
    ): ImportRowIdentityMatch {
        val scored = orderedCandidates
            .filter { it.memberId !in usedMemberIds }
            .map { it to NameSimilarity.similarity(rawName, it.canonicalName) }
            .sortedByDescending { it.second }
        val bestEntry = scored.firstOrNull()
        if (bestEntry == null || bestEntry.second < FUZZY_CONFIRM_THRESHOLD) {
            // < 0.5 或无候选：不提示，直接作为新成员（PRD FR-1.5）。
            return ImportRowIdentityMatch(
                rowIndex = rowIndex,
                rawName = rawName,
                gate = IdentityMatchGate.NO_MATCH,
                suggestions = emptyList(),
                bestSuggestion = null,
                recommendedLinkStatus = LinkStatus.CONFIRMED,
                alternativeCandidateCount = 0,
            )
        }

        usedMemberIds += bestEntry.first.memberId
        val gate = when {
            bestEntry.second >= FUZZY_AUTO_THRESHOLD && !bestEntry.first.inRoster ->
                IdentityMatchGate.RETURN_SUSPECTED
            bestEntry.second >= FUZZY_AUTO_THRESHOLD -> IdentityMatchGate.FUZZY_AUTO
            else -> IdentityMatchGate.FUZZY_CONFIRM
        }
        val best = MemberSuggestion(
            memberId = bestEntry.first.memberId,
            canonicalName = bestEntry.first.canonicalName,
            similarity = bestEntry.second,
            inRoster = bestEntry.first.inRoster,
        )
        val others = scored.filter { it.first.memberId != bestEntry.first.memberId }
        return buildMatch(rowIndex, rawName, gate, best, others)
    }

    /**
     * 组装一行的匹配结果：best 永远排第一，其余候选只保留相似度 ≥ 0.5 的，
     * 按相似度降序、同分沿用候选稳定次序（`others` 传入时已是稳定次序）。
     */
    private fun buildMatch(
        rowIndex: Int,
        rawName: String,
        gate: IdentityMatchGate,
        best: MemberSuggestion,
        others: List<Pair<MemberCandidateProfile, Double>>,
    ): ImportRowIdentityMatch {
        val alternatives = others
            .filter { it.second >= FUZZY_CONFIRM_THRESHOLD }
            .sortedByDescending { it.second }
        val suggestions = buildList {
            add(best)
            alternatives.take(MAX_REPORTED_ALTERNATIVES).forEach { (profile, similarity) ->
                add(
                    MemberSuggestion(
                        memberId = profile.memberId,
                        canonicalName = profile.canonicalName,
                        similarity = similarity,
                        inRoster = profile.inRoster,
                    ),
                )
            }
        }.take(MAX_SUGGESTIONS)

        return ImportRowIdentityMatch(
            rowIndex = rowIndex,
            rawName = rawName,
            gate = gate,
            suggestions = suggestions,
            bestSuggestion = best,
            recommendedLinkStatus = recommendedLinkStatus(gate),
            alternativeCandidateCount = alternatives.size.coerceAtMost(MAX_REPORTED_ALTERNATIVES),
        )
    }

    /** 只有唯一 exact 命中（与无候选新建）算「已确认」，其余启发式一律 pending（PRD FR-1.10）。 */
    private fun recommendedLinkStatus(gate: IdentityMatchGate): LinkStatus = when (gate) {
        IdentityMatchGate.EXACT_UNIQUE, IdentityMatchGate.NO_MATCH -> LinkStatus.CONFIRMED
        IdentityMatchGate.EXACT_AMBIGUOUS,
        IdentityMatchGate.RETURN_SUSPECTED,
        IdentityMatchGate.FUZZY_AUTO,
        IdentityMatchGate.FUZZY_CONFIRM,
        -> LinkStatus.PENDING
    }
}
