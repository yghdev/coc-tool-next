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
        // 主键是名次：花名册的行序就是名次顺序，与战报对齐。名次未知的排最后，
        // 再用首次出现顺序（order）做 tiebreak，保证输出稳定。
        return merged.sortedWith(
            compareBy(
                { if (it.rank > 0) it.rank else Int.MAX_VALUE },
                { if (it.order >= 0) it.order else Int.MAX_VALUE },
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
        // 捐赠数优先：名字会读错（GuoAn → QuoAn），名次会缺失，职位只有四种。
        // 「名次 + 近期增援 + 近期收到」里有 ≥2 项一致就是同一个人；判不出来再走下面的名字/指纹。
        cluster.firstOrNull { sameByFields(it, line) }?.let { return true }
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

    /**
     * 三个稳定字段里有两项及以上相同 → 同一条成员行。
     *
     * 为什么是「两票」而不是「全票」：名次在滚动截屏里偶有缺失，捐赠数也可能被读成空；
     * 要求三项全对等于放弃这条判据。两票的误合并概率极低——两个不同成员的名次、增援数、
     * 收到数同时撞上两个，几乎不会发生。
     *
     * 名字**不参与**这里：它正是会读错的那个字段（GuoAn / QuoAn 是同一个人被读成两种写法）。
     */
    fun sameByFields(a: RosterLine, b: RosterLine): Boolean {
        var votes = 0
        if (a.rank > 0 && a.rank == b.rank) votes++
        // 0 是「没捐过 / 没收到过」，不是「恰好相等」：真机素材里大量成员两列都是 0，
        // 把它们算成两票会把完全不同的成员并成一个人（实测把名次 8/10/31 三条并成一条）。
        if (a.donated != null && a.donated > 0 && a.donated == b.donated) votes++
        if (a.received != null && a.received > 0 && a.received == b.received) votes++
        return votes >= 2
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
            traceSource = best.source,
            // 捐赠数只做判据、不进花名册数据；合并后留一条非空值，供下一次比对与日志核对。
            donated = group.firstNotNullOfOrNull { it.donated },
            received = group.firstNotNullOfOrNull { it.received },
        )
    }

    private fun completeness(line: RosterLine): Int {
        var score = 0
        if (line.donated != null) score++
        if (line.received != null) score++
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
