package cococr.roster

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class RosterFingerprintTest {

    private fun image(invert: Boolean): BufferedRgbImage {
        val w = 120
        val h = 60
        val px = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val base = (x * 37 + y * 17) % 256
            val v = if (invert) 255 - base else base
            px[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return BufferedRgbImage(w, h, px)
    }

    @Test
    fun sameImageSameHash() {
        val h1 = RosterFingerprint.dHash(image(false))
        val h2 = RosterFingerprint.dHash(image(false))
        assertEquals(h1, h2)
        assertTrue(RosterFingerprint.same(h1, h2))
    }

    @Test
    fun differentImageFarHash() {
        val h1 = RosterFingerprint.dHash(image(false))
        val h2 = RosterFingerprint.dHash(image(true))
        assertNotEquals(h1, h2)
        assertTrue(RosterFingerprint.hamming(h1, h2) > RosterFingerprint.SAME_THRESHOLD)
    }
}
