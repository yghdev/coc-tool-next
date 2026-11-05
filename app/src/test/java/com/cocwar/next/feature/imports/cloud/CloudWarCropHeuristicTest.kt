package com.cocwar.next.feature.imports.cloud

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * COC 截图表格区域启发式裁剪测试（M4）。
 *
 * 用合成 Bitmap（深色背景 + 浅色表格）验证：
 * - 横屏表格截图会被裁掉左右游戏背景，且安全边距保证表格/姓名/星数不被切；
 * - 竖屏、全黑、整屏全亮一律回退整图（宁可不裁）。
 */
@RunWith(AndroidJUnit4::class)
class CloudWarCropHeuristicTest {

    @Test
    fun `横屏表格截图检测出包含表格的裁剪矩形`() {
        val bitmap = tableScreenshot()

        val rect = CloudWarCropHeuristic.detect(bitmap)

        assertNotNull(rect)
        rect!!
        // 裁剪矩形必须完整包住表格（不能裁掉姓名/星数所在的表格区）。
        assertTrue("left=${rect.left} 应 ≤ 200", rect.left <= 200)
        assertTrue("right=${rect.right} 应 ≥ 600", rect.right >= 600)
        assertTrue("top=${rect.top} 应 ≤ 100", rect.top <= 100)
        assertTrue("bottom=${rect.bottom} 应 ≥ 300", rect.bottom >= 300)
        // 确实去掉了左右游戏背景（整图 800 宽）。
        assertTrue("应裁掉左侧背景", rect.left > 0)
        assertTrue("应裁掉右侧背景", rect.right < bitmap.width)
    }

    @Test
    fun `裁剪结果尺寸与矩形一致且中心仍是表格颜色`() {
        val bitmap = tableScreenshot()
        val rect = CloudWarCropHeuristic.detect(bitmap)!!

        val cropped = CloudWarCropHeuristic.crop(bitmap, rect)

        assertTrue(cropped.width == rect.width)
        assertTrue(cropped.height == rect.height)
        assertTrue(cropped.getPixel(cropped.width / 2, cropped.height / 2) == TABLE_COLOR)
    }

    @Test
    fun `竖屏截图回退整图不裁剪`() {
        // 竖屏手机截图：宽 < 高。
        val bitmap = brightRectBitmap(width = 400, height = 800, left = 100, right = 300, top = 200, bottom = 600)

        assertNull(CloudWarCropHeuristic.detect(bitmap))
    }

    @Test
    fun `全黑截图检测失败回退整图`() {
        assertNull(CloudWarCropHeuristic.detect(solidBitmap(width = 800, height = 400, color = Color.BLACK)))
    }

    @Test
    fun `整屏全亮时不裁剪避免切掉内容`() {
        assertNull(CloudWarCropHeuristic.detect(solidBitmap(width = 800, height = 400, color = TABLE_COLOR)))
    }

    private fun tableScreenshot(): Bitmap = brightRectBitmap(
        width = 800,
        height = 400,
        left = 200,
        right = 600,
        top = 100,
        bottom = 300,
    )

    private fun solidBitmap(width: Int, height: Int, color: Int): Bitmap {
        val pixels = IntArray(width * height) { color }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun brightRectBitmap(
        width: Int,
        height: Int,
        left: Int,
        right: Int,
        top: Int,
        bottom: Int,
    ): Bitmap {
        val pixels = IntArray(width * height) { BACKGROUND_COLOR }
        for (y in top until bottom) {
            for (x in left until right) {
                pixels[y * width + x] = TABLE_COLOR
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private companion object {
        /** 游戏深色背景（灰度约 28）。 */
        val BACKGROUND_COLOR: Int = Color.rgb(20, 30, 45)

        /** 表格浅色底（灰度约 224）。 */
        val TABLE_COLOR: Int = Color.rgb(235, 225, 195)
    }
}
