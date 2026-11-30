package com.cocwar.next.core.platform.ocr

import android.graphics.Bitmap
import cococr.android.AndroidImage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AndroidImageCropTest {

    @Test
    fun crop_uses_exclusive_right_bottom_bounds() {
        val bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val image = AndroidImage(bitmap)

        val full = image.crop(0, 0, 10, 10)
        assertEquals(10, full.width)
        assertEquals(10, full.height)

        val half = image.crop(0, 0, 5, 5)
        assertEquals(5, half.width)
        assertEquals(5, half.height)
    }
}
