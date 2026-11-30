package cococr.roster

import cococr.NameMatch

/**
 * 跨帧合并（花名册）：**名字主键**，rank 只做可选排序/校验；名字不可靠时用行 dHash 兜底。
 *
 * 规则：
 * - 非空名字按归一化名字分组；名字为空按指纹分组；
 * - 同名候选里，如果行指纹分成多个簇（同名不同人），按 dHash Hamming 距离再分；
 * - 每簇选“字段更完整”的一行做基准，role/rank 缺失时从同簇其他行补；
 * - 输出按首次出现顺序（帧序 + 帧内行号）排序，不再把无名次行硬塞到末尾。
 */
object RosterMerge {

    /**
     * @param knownNames 现有花名册 canonical 名；传了就先用编辑距离把 OCR 名归一到已知身份，再分组。
     */
    fun merge(lines: List<RosterLine>, knownNames: List<String> = emptyList()): List<RosterLine> {
        if (lines.isEmpty()) return emptyList()
        val normalized = lines
            .map { it.copy(name = canonicalName(it.name, knownNames)) }
            .sortedWith(compareBy({ it.order }, { it.rank }))
        val clusters = ArrayList<MutableList<RosterLine>>()
        for (line in normalized) {
            val target = clusters.firstOrNull { cluster -> canJoin(cluster, line) }
            if (target != null) target.add(line) else clusters.add(mutableListOf(line))
        }
        val merged = clusters.map { mergeCluster(it, knownNames) }
        return merged.sortedWith(
            compareBy(
                { if (it.order >= 0) it.order else Int.MAX_VALUE },
                { if (it.rank > 0) it.rank else Int.MAX_VALUE },
                { it.name },
            ),
        )
    }

    /**
     * 能否加入同一簇：
     * - 同一帧的两条观察永远不能合并（一个人不会在同一屏出现两次）；
     * - 有指纹时按 Hamming 距离判断，名字不再作为主键；
     * - 没指纹时退回名字 + 同帧保护，兼容旧路线/测试。
     */
    private fun canJoin(cluster: List<RosterLine>, line: RosterLine): Boolean {
        if (cluster.any { sameFrame(it.source, line.source) && it.source != line.source }) return false
        return cluster.any { other ->
            // 名字是主键：两边都有名字且不同，绝不因为指纹相近就合并。
            // 指纹只用于同名候选（或名字缺失）之间的重复判定。
            val namesCompatible = other.name.isBlank() || line.name.isBlank() ||
                normalizeName(other.name) == normalizeName(line.name)
            if (!namesCompatible) return@any false
            if (line.fingerprint == 0L || other.fingerprint == 0L) {
                line.fingerprint == 0L && other.fingerprint == 0L &&
                    normalizeName(other.name) == normalizeName(line.name)
            } else {
                RosterFingerprint.same(other.fingerprint, line.fingerprint)
            }
        }
    }

    private fun sameFrame(a: String, b: String): Boolean {
        val fa = a.substringBefore("#", a)
        val fb = b.substringBefore("#", b)
        return fa.isNotEmpty() && fa == fb
    }

    private fun mergeCluster(group: List<RosterLine>, knownNames: List<String>): RosterLine {
        val best = group.sortedWith(
            compareByDescending<RosterLine> { completeness(it) }
                .thenBy { if (it.order >= 0) it.order else Int.MAX_VALUE },
        ).first()
        val rank = topInt(group.map { it.rank }.filter { it > 0 })
        val order = group.map { it.order }.filter { it >= 0 }.minOrNull() ?: -1
        val fingerprint = best.fingerprint.takeIf { it != 0L }
            ?: group.firstOrNull { it.fingerprint != 0L }?.fingerprint
            ?: 0L
        return RosterLine(
            rank = rank ?: -1,
            name = canonicalName(top(group.map { it.name }).ifEmpty { best.name }, knownNames),
            role = top(group.map { it.role }),
            source = group.map { it.source }.filter { it.isNotEmpty() }.distinct().joinToString(","),
            rankFromOcr = group.any { it.rankFromOcr },
            fingerprint = fingerprint,
            order = order,
        )
    }

    private fun completeness(line: RosterLine): Int {
        var score = 0
        if (line.role.isNotBlank()) score++
        if (line.rank > 0) score++
        if (line.rankFromOcr) score++
        if (line.fingerprint != 0L) score++
        return score
    }

    private fun canonicalName(name: String, knownNames: List<String>): String {
        if (name.isBlank() || knownNames.isEmpty()) return name
        return NameMatch.match(name, knownNames).name
    }

    private fun normalizeName(name: String): String =
        name.replace('\u00A0', ' ').trim().replace(Regex("\\s+"), " ").lowercase()

    private fun top(values: List<String>): String =
        values.filter { it.isNotEmpty() }
            .groupingBy { it }.eachCount().entries.maxByOrNull { it.value }?.key ?: ""

    private fun topInt(values: List<Int>): Int? =
        values.groupingBy { it }.eachCount().entries.maxByOrNull { it.value }?.key
}
