package cococr

import kotlin.math.max

/** 战报 OCR 前的排名去重：与花名册 rank montage 同一思路。 */
object WarRankDedupe {
    data class Result(val candidates: List<WarRowDedupe.Candidate>, val applied: Boolean, val debug: String)

    private const val COLUMNS = 8
    private const val GAP = 8
    private const val BACKGROUND = 0xFFFFFFFF.toInt()

    fun montage(candidates: List<WarRowDedupe.Candidate>): RgbImage? {
        if (candidates.isEmpty()) return null
        val cells = candidates.map { candidate ->
            val image = candidate.strip.image
            image.crop(0, 0, max(1, image.width * 10 / 100), image.height)
        }
        val cellW = cells.maxOf { it.width }
        val cellH = cells.maxOf { it.height }
        val rows = (cells.size + COLUMNS - 1) / COLUMNS
        val width = COLUMNS * cellW + (COLUMNS + 1) * GAP
        val height = rows * cellH + (rows + 1) * GAP
        val placed = ArrayList<Pair<RgbImage, IntArray>>(cells.size)
        cells.forEachIndexed { index, image ->
            val col = index % COLUMNS
            val row = index / COLUMNS
            placed += image to intArrayOf(GAP + col * (cellW + GAP), GAP + row * (cellH + GAP))
        }
        return CompositeImage(width, height, BACKGROUND, placed)
    }

    fun parse(text: String, expected: Int): List<Int?> {
        val values = Regex("\\d+").findAll(text).mapNotNull { it.value.toIntOrNull() }.toList()
        return when {
            values.size == expected -> values
            values.size < expected -> values + List(expected - values.size) { null }
            else -> values.take(expected)
        }
    }

    fun select(candidates: List<WarRowDedupe.Candidate>, ranks: List<Int?>): Result {
        if (ranks.size != candidates.size) return Result(candidates, false, "rank count mismatch")
        if (ranks.count { it != null && it > 0 } < candidates.size / 2) return Result(candidates, false, "rank too few")
        val kept = LinkedHashMap<Int, WarRowDedupe.Candidate>()
        val unknown = ArrayList<WarRowDedupe.Candidate>()
        var collisions = 0
        candidates.forEachIndexed { index, candidate ->
            val rank = ranks[index]?.takeIf { it in 1..50 }
            if (rank == null) {
                // 排名 OCR 失败的行不能丢；保留后由最终 rank/视觉合并兜底。
                unknown += candidate
                return@forEachIndexed
            }
            val previous = kept[rank]
            if (previous == null) {
                kept[rank] = candidate
                return@forEachIndexed
            }
            // 名次撞车：**先看视觉指纹**。名次 OCR 一次读错就会让两条不同的行撞名次，
            // 只认名次文本会把真实成员行整条删掉（真机 rank 2/7/16 就是这样丢的）。
            // 指纹对不上 = 两条不同的行，两条都要留；只有视觉上也判为同一行才允许去重。
            collisions++
            if (WarRowDedupe.sameVisualRow(candidate, previous)) {
                // 同一条视觉行：以后出现的为准（滚动重叠时后一帧通常更完整）。
                if (candidate.frameOrder >= previous.frameOrder) kept[rank] = candidate
            } else {
                unknown += candidate
            }
        }
        val selected = (kept.values + unknown).sortedWith(compareBy({ it.frameOrder }, { it.strip.index }))
        // 撞车面过大（且不止一处）说明这次排名 montage 整体不可信，宁可整批回退也不冒丢行的风险。
        // 少量撞车是正常的：逐条视觉判定已经把它们各自留下，不需要整体回退。
        if (collisions >= 2 && collisions * 3 > candidates.size) {
            return Result(candidates, false, "rank collisions too many")
        }
        if (selected.size < candidates.size / 3) return Result(candidates, false, "dedupe too aggressive")
        return Result(selected, true, "rank dedupe")
    }

    private class CompositeImage(
        override val width: Int,
        override val height: Int,
        private val background: Int,
        private val cells: List<Pair<RgbImage, IntArray>>,
    ) : RgbImage {
        override fun pixel(x: Int, y: Int): Int {
            for ((image, origin) in cells) {
                val lx = x - origin[0]
                val ly = y - origin[1]
                if (lx in 0 until image.width && ly in 0 until image.height) return image.pixel(lx, ly)
            }
            return background
        }

        override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): RgbImage = object : RgbImage {
            override val width: Int = (x1 - x0).coerceAtLeast(1)
            override val height: Int = (y1 - y0).coerceAtLeast(1)
            override fun pixel(x: Int, y: Int): Int = this@CompositeImage.pixel(x + x0, y + y0)
            override fun crop(xa: Int, ya: Int, xb: Int, yb: Int): RgbImage =
                this@CompositeImage.crop(x0 + xa, y0 + ya, x0 + xb, y0 + yb)
        }
    }
}