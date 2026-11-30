package cococr.roster

import cococr.RgbImage

/**
 * OCR 前的跨帧去重：名次徽章是行在花名册里的稳定键。
 *
 * 不预设 50 行、不预设帧数：先把每行名次徽章拼成一张 montage，交给同一次
 * OCR 读数字；再按「同一帧名次连续」推断每帧起始名次，按实际出现的名次
 * 保留一张。读不出来/结果异常时原样返回，绝不让去重吞掉行。
 */
object RosterRankDedupe {

    data class Result(
        val requests: List<RosterOcrRequest>,
        val applied: Boolean,
        val debug: String = "",
    )

    /** 所有行都必须有 rankImage；缺一张就不拼，避免 OCR 与请求错位。 */
    fun montage(requests: List<RosterOcrRequest>, columns: Int = 5): BufferedRgbImage? {
        if (requests.isEmpty() || requests.any { it.rankImage == null }) return null
        return RosterImages.montage(
            cells = requests.map { requireNotNull(it.rankImage) },
            columns = columns.coerceAtLeast(1),
            scale = 2,
            gap = 8,
            background = RosterGeometry.WHITE,
            grid = 0xFFCCCCCC.toInt(),
        )
    }

    /** 只取 HTML 表格/文本里的数字；返回按阅读顺序的 rank，读不到为 null。 */
    fun parse(text: String, expected: Int): List<Int?> {
        val cells = Regex("(?is)<t[dh][^>]*>(.*?)</t[dh]>").findAll(text)
            .map { it.groupValues[1] }
            .toList()
        val source = if (cells.isNotEmpty()) cells else text.split(Regex("[\\s,，|]+"))
        val values = ArrayList<Int?>()
        for (cell in source) {
            val n = Regex("\\d+").find(cell)?.value?.toIntOrNull()
            values += n
        }
        return when {
            values.size == expected -> values
            values.size < expected -> values + List(expected - values.size) { null }
            else -> values.take(expected)
        }
    }

    /**
     * [ranks] 与 [requests] 一一对应。
     *
     * 去重优先级：名次 OCR → 同帧连续名次推断 → 跨帧同名次保留一行 → 行视觉指纹兜底。
     * 任何一层判不出来就保留，绝不为去重吞行。
     */
    fun select(
        requests: List<RosterOcrRequest>,
        ranks: List<Int?>,
    ): Result {
        if (requests.isEmpty()) return Result(requests, false, "没有请求")
        if (ranks.size != requests.size) return Result(requests, false, "rank 数量不匹配")

        // 名次完全读不出来时不做任何去重：宁可重复上传，也不能靠指纹吞行。
        if (ranks.count { it != null && it > 0 } * 2 < requests.size) {
            return Result(requests, false, "名次 OCR 不足一半，跳过去重")
        }

        val groups = LinkedHashMap<String, MutableList<Int>>()
        requests.forEachIndexed { index, request ->
            val frame = request.id.substringBefore("#")
            groups.getOrPut(frame) { mutableListOf() }.add(index)
        }

        // 每帧名次连续：枚举起始名次，取与 OCR 数字吻合最多的起点，补出该帧缺失名次。
        val inferred = IntArray(requests.size) { -1 }
        var inferredFrames = 0
        for ((_, indexes) in groups) {
            val observed = indexes.map { ranks[it] }
            val nonNull = observed.filterNotNull()
            val rows = indexes.size
            if (nonNull.isNotEmpty()) {
                // 起点只在「能对上 OCR 数字」的位置里挑：null 不参与打分，否则整帧全空时谁都能当起点。
                val maxStart = (nonNull.maxOrNull() ?: 1) + rows + 5
                var bestStart = 1
                var bestScore = -1
                for (start in 1..maxStart) {
                    val score = observed.indices.count { i ->
                        val v = observed[i]
                        v != null && v == start + i
                    }
                    if (score > bestScore) {
                        bestScore = score
                        bestStart = start
                    }
                }
                if (bestScore >= 1) {
                    observed.indices.forEach { i ->
                        val rank = observed[i] ?: (bestStart + i)
                        if (rank > 0) inferred[indexes[i]] = rank
                    }
                    inferredFrames++
                }
            }
            observed.indices.forEach { i ->
                val rank = observed[i]
                if (rank != null && rank > 0) inferred[indexes[i]] = rank
            }
        }

        // 按推断名次去重；名次仍未知的行保留，交给指纹兜底。
        val keptByRank = LinkedHashMap<Int, Int>()
        val unknown = ArrayList<Int>()
        requests.indices.forEach { index ->
            val rank = inferred[index]
            if (rank <= 0) {
                unknown.add(index)
            } else if (!keptByRank.containsKey(rank)) {
                keptByRank[rank] = index
            }
        }

        val selected = ArrayList<Int>(keptByRank.size + unknown.size)
        selected.addAll(keptByRank.entries.sortedBy { it.key }.map { it.value })
        // 未知名次的行用身份图指纹跨帧去重：与已保留行几乎同图就合并。
        val keptFingerprints = selected.mapNotNull { fingerprintOf(requests[it]) }.toMutableList()
        for (index in unknown) {
            val fingerprint = fingerprintOf(requests[index])
            val frame = requests[index].id.substringBefore("#")
            val duplicate = fingerprint != null && selected.indices.any { keptIndex ->
                requests[keptIndex].id.substringBefore("#") != frame &&
                    fingerprintOf(requests[keptIndex])?.let {
                        RosterFingerprint.distance(it, fingerprint) <= RosterFingerprint.SAME_THRESHOLD
                    } == true
            }
            if (!duplicate) {
                selected.add(index)
                if (fingerprint != null) keptFingerprints.add(fingerprint)
            }
        }
        selected.sort()

        if (selected.size < requests.size / 2) {
            return Result(requests, false, "去重后仅 ${selected.size}/${requests.size} 行，回退原列表")
        }
        return Result(
            requests = selected.map { requests[it] },
            applied = selected.size < requests.size,
            debug = "按名次去重 ${requests.size} → ${selected.size}，推断帧 $inferredFrames，未知名次 ${unknown.size}",
        )
    }

    private fun fingerprintOf(request: RosterOcrRequest): Long? {
        val image = request.identityImage ?: request.image
        // 过小的图（测试占位图）指纹不可比，直接视为未知。
        if (image.width < 8 || image.height < 8) return null
        return RosterFingerprint.dHashFull(image)
    }
}