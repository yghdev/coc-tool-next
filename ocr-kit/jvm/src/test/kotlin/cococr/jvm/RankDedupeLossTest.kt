package cococr.jvm

import cococr.RowStrip
import cococr.RowFingerprint
import cococr.WarRankDedupe
import cococr.WarRowDedupe
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * 排名去重不得吞掉真实行（PRD FR-7.7 回归锁）。
 *
 * 真机现象：9 帧战报识别出 35 行，但溯源长图只有 32 行——rank 2 / 7 / 16 三条
 * 「0 星 · 未使用」整行凭空消失，CSV 里只剩空名占位行。
 *
 * 根因：[WarRankDedupe.select] 只认排名 montage 读出的名次文本。名次 OCR 把两条视觉上
 * 完全不同的行读成同一个名次时，后一条直接覆盖前一条，**没有任何视觉佐证**就丢掉一整条
 * 真实成员行。这与该模块自己写的「判不准就一行都不删」相悖。
 */
class RankDedupeLossTest {

    /** 造一条视觉上可区分的行条带：不同位置画灰度块，模拟不同成员行。 */
    private fun image(seed: Int): JvmImage {
        val w = 120
        val h = 130
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, 0xFFFFFFFF.toInt())
        // 每个 seed 的色块位置不同 → 签名差得远。
        val top = (seed * 17) % (h - 30)
        for (y in top until top + 24) for (x in 4 until w / 2) img.setRGB(x, y, 0xFF303030.toInt())
        return JvmImage(img)
    }

    private fun candidate(index: Int, frameOrder: Int, seed: Int): WarRowDedupe.Candidate {
        val im = image(seed)
        return WarRowDedupe.Candidate(
            frame = "frame" + frameOrder,
            frameOrder = frameOrder,
            strip = RowStrip(index = index, top = 0, bottom = im.height, image = im),
            star = 0,
            fingerprint = RowFingerprint.dHashFull(im),
            signature = RowFingerprint.signature(im),
            rankSignature = RowFingerprint.signature(im, 0, 8),
        )
    }

    @Test
    fun collidingRanksMustNotDropDistinctRows() {
        // 5 条视觉上完全不同的行，但排名 OCR 把它们全读成名次 1。
        val candidates = (0 until 5).map { candidate(index = it, frameOrder = 0, seed = it) }
        val result = WarRankDedupe.select(candidates, List(5) { 1 })
        // 名次全撞车 = 排名 OCR 不可信，必须整体回退，一行都不能删。
        assertEquals(
            5,
            result.candidates.size,
            "名次全撞车时不应去重，实际保留 " + result.candidates.size + " 条",
        )
    }

    @Test
    fun distinctRanksStillDeduplicate() {
        // 同一条视觉行在两帧各出现一次，名次都是 3：这是真重复，应该去掉一条。
        val same = candidate(index = 0, frameOrder = 0, seed = 7)
        val sameLater = candidate(index = 0, frameOrder = 1, seed = 7)
        val other = candidate(index = 1, frameOrder = 0, seed = 9)
        val result = WarRankDedupe.select(listOf(same, other, sameLater), listOf(3, 4, 3))
        assertEquals(2, result.candidates.size, "真重复应被去掉一条")
    }
}
