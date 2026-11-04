package com.cocwar.next.domain.identity

import com.cocwar.next.domain.imports.identity.NameSimilarity

/**
 * 合并建议规划（PRD FR-6.10「疑似同一人」）。
 *
 * 判定一个身份对是否值得建议合并：
 * 1. 名字相似度 ≥ 阈值（默认 0.8，复用 PRD FR-1.5 的 [NameSimilarity] 算法）；
 * 2. **两身份从未在同一场战报里出现**（`eventIds` 交集为空）——
 *    同场同时出现说明不是同一人，或数据本身有误，不能建议合并（FR-6.7 同一闸门）。
 *
 * 只给建议，不执行合并也不改数据；用户点「合并」后仍要走 [MergeMemberValidator] 的完整校验。
 */
object MergeSuggestionPlanner {

    /** 默认相似度阈值（PRD FR-6.10：≥ 0.8）。 */
    const val DEFAULT_THRESHOLD: Double = 0.8

    /**
     * 计算合并建议。
     *
     * - [histories] 按 `memberId` 去重（保留首次出现），不会出现自己和自己组合；
     * - 结果对的成员顺序统一为「`memberId` 较小者为 first」，与入参顺序无关；
     * - 排序：相似度降序 → first 名字升序 → second 名字升序 → memberId 稳定；
     * - 不修改入参。
     *
     * @param threshold 相似度阈值，必须在 `0.0..1.0`；`similarity == threshold` 也建议（≥ 语义）。
     */
    fun suggest(
        histories: List<MemberEventHistory>,
        threshold: Double = DEFAULT_THRESHOLD,
    ): List<MergeSuggestion> {
        require(threshold in 0.0..1.0) { "相似度阈值必须在 0.0..1.0：$threshold" }

        val uniqueHistories = LinkedHashMap<Long, MemberEventHistory>()
        histories.forEach { history -> uniqueHistories.putIfAbsent(history.member.id, history) }
        val candidates = uniqueHistories.values.toList()

        val suggestions = mutableListOf<MergeSuggestion>()
        for (i in candidates.indices) {
            for (j in i + 1 until candidates.size) {
                val left = candidates[i]
                val right = candidates[j]
                if (left.eventIds.any { it in right.eventIds }) continue

                val similarity = NameSimilarity.similarity(
                    left.member.canonicalName,
                    right.member.canonicalName,
                )
                if (similarity < threshold) continue

                // 统一以 memberId 小者为 first，保证同一对与入参顺序无关。
                val (first, second) = if (left.member.id < right.member.id) {
                    left to right
                } else {
                    right to left
                }
                suggestions += MergeSuggestion(
                    first = first.member,
                    second = second.member,
                    similarity = similarity,
                )
            }
        }

        return suggestions.sortedWith(
            compareByDescending<MergeSuggestion> { it.similarity }
                .thenBy { it.first.canonicalName }
                .thenBy { it.second.canonicalName }
                .thenBy { it.first.id }
                .thenBy { it.second.id },
        )
    }
}
