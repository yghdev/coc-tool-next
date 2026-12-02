package cococr.roster

/**
 * 花名册名次补全（PRD FR-6.11）。
 *
 * 名次只有一个合法来源：**截图上的名次徽章经 OCR 读出**。读不出来就是未知（-1），
 * 绝不能拿「帧内第几行」顶上——一旦某行没被检出，后面所有行的行号都会前移一位，
 * 用行号当名次会把整段名次集体错位，比留空更糟。
 *
 * 允许的推断只有一种：**同一帧内**按行位置线性外推。帧内行是连续切出来的，
 * 第 p 行与第 p0 行的名次差应当等于位置差，即「名次 − 位置」在同一帧内是常数。
 *
 * 这个常数还顺带解决了徽章被盖住的误读：成员在线时头像上的绿色圆点会压住名次数字，
 * OCR 会凭空编一个数字（实测把 4 读成 31、16 读成 26、23 读成 30），表现为同一帧里
 * 冒出两个重复名次、同时别的名次消失。孤立地不符合帧内常数的那个读数一律降级为未知，
 * 再按常数补回真值；**成组出现的第二个常数不降级**——那更像帧内真的漏了一行，宁可不动。
 */
object RosterRankResolver {

    /** 一帧内至少需要这么多互相一致的读数，才敢认定常数并据此改写。 */
    private const val MIN_ANCHORS = 2

    /**
     * 按帧补全并纠正名次。
     *
     * 帧由 [RosterLine.source] 的 `帧名#行号` 解析（NAME_CELL 路线）；没有该格式的来源
     * （整面板路线）无法定位行号，原样返回，一行都不猜。
     */
    fun resolve(lines: List<RosterLine>): List<RosterLine> {
        if (lines.isEmpty()) return lines
        val byFrame = LinkedHashMap<String, MutableList<Int>>()
        lines.forEachIndexed { index, line ->
            val frame = line.source.substringBefore("#", "")
            if (frame.isEmpty()) return@forEachIndexed
            if (line.source.substringAfterLast("#", "").toIntOrNull() == null) return@forEachIndexed
            byFrame.getOrPut(frame) { mutableListOf() }.add(index)
        }
        if (byFrame.isEmpty()) return lines
        val out = lines.toMutableList()
        for ((_, indexes) in byFrame) {
            val positions = indexes.map { lines[it].source.substringAfterLast("#").toInt() }
            val counts = offsetCounts(positions, indexes.map { lines[it].rank })
            val best = counts.maxByOrNull { it.value } ?: continue
            if (best.value < MIN_ANCHORS) continue
            indexes.indices.forEach { i ->
                val current = out[indexes[i]]
                val inferred = positions[i] + best.key
                if (inferred <= 0) return@forEach
                val own = current.rank - positions[i]
                if (current.rank > 0 && own == best.key) return@forEach
                // 只有**孤立**的异常读数才改写。若某个不同的常数同样拿到 MIN_ANCHORS 以上支持，
                // 说明这一帧确实成段偏移（中间漏了行），硬改会把真名次改坏，一律不动。
                val isolated = current.rank <= 0 || (counts[own] ?: 0) < MIN_ANCHORS
                if (!isolated) return@forEach
                out[indexes[i]] = current.copy(rank = inferred, rankFromOcr = false)
            }
        }
        return out
    }

    /** 帧内各「名次 − 位置」常数的出现次数。 */
    private fun offsetCounts(positions: List<Int>, ranks: List<Int>): Map<Int, Int> {
        val counts = LinkedHashMap<Int, Int>()
        ranks.forEachIndexed { i, rank ->
            if (rank <= 0) return@forEachIndexed
            val offset = rank - positions[i]
            counts[offset] = (counts[offset] ?: 0) + 1
        }
        return counts
    }
}
