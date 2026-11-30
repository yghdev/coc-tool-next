package com.cocwar.next.domain.identity

import com.cocwar.next.domain.imports.identity.NameSimilarity

/** 回归候选的输入画像（来自 Member + 历史 rawName/别名）。 */
data class ReturnCandidateProfile(
    val memberId: Long,
    val canonicalName: String,
    val aliases: List<String> = emptyList(),
    val inRoster: Boolean,
    /** 最近一次参战/离队时间，仅用于同分排序。 */
    val lastSeenAt: Long? = null,
) {
    init {
        require(memberId > 0L)
        require(canonicalName.isNotBlank())
    }
}

data class ReturnCandidate(
    val memberId: Long,
    val canonicalName: String,
    val matchedName: String,
    val similarity: Double,
    val lastSeenAt: Long?,
)

/**
 * 旧成员回归建议（只读、纯函数）。
 *
 * 只在“准备新建 Member”前调用；候选范围 = 当前不在册的成员。
 * 精确同名/曾用名优先级最高；其余按归一化相似度 ≥ 0.6。
 * 永远不自动绑定，由预览页让用户确认。
 */
object ReturnCandidatePlanner {

    const val MIN_SIMILARITY: Double = 0.6

    fun suggest(
        rawName: String,
        profiles: List<ReturnCandidateProfile>,
        usedMemberIds: Set<Long> = emptySet(),
        limit: Int = 5,
    ): List<ReturnCandidate> {
        if (rawName.isBlank() || limit <= 0) return emptyList()
        return profiles.asSequence()
            .filter { !it.inRoster && it.memberId !in usedMemberIds }
            .mapNotNull { profile ->
                val names = (listOf(profile.canonicalName) + profile.aliases)
                    .filter { it.isNotBlank() }
                    .distinct()
                val exact = names.firstOrNull { it == rawName }
                if (exact != null) {
                    ReturnCandidate(profile.memberId, profile.canonicalName, exact, 1.0, profile.lastSeenAt)
                } else {
                    val best = names.maxByOrNull { NameSimilarity.similarity(rawName, it) } ?: return@mapNotNull null
                    val score = NameSimilarity.similarity(rawName, best)
                    if (score < MIN_SIMILARITY) null
                    else ReturnCandidate(profile.memberId, profile.canonicalName, best, score, profile.lastSeenAt)
                }
            }
            .sortedWith(
                compareByDescending<ReturnCandidate> { it.similarity }
                    .thenByDescending { it.lastSeenAt ?: Long.MIN_VALUE }
                    .thenBy { it.memberId },
            )
            .take(limit)
            .toList()
    }
}
