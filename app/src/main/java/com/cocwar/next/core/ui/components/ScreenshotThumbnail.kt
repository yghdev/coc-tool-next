package com.cocwar.next.core.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 截图缩略图（UI-DESIGN-SPEC 7.7.3 材料卡缩略图行）。
 *
 * 大图必须降采样：一屏截图动辄 1080x2400，直接解码 4 张就会 OOM。
 * path 为空（文件已删 / 文件名非法 / Preview 渲染）时只画中性底，
 * 不抛错也不弹提示——缩略图只是辅助识别，缺一张不该打断主流程。
 */
@Composable
fun ScreenshotThumbnail(
    path: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val inspection = LocalInspectionMode.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = if (path == null || inspection) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeSampled(path) }
        }
    }
    Box(
        modifier = modifier
            .clip(LocalCocWarShapes.current.inset)
            .background(LocalCocWarColors.current.surfaceSecondary),
    ) {
        bitmap?.let { image ->
            Image(
                bitmap = image,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** 按 2 的幂降采样解码；长边上限 [THUMBNAIL_LONG_EDGE_PX]，失败返回 null。 */
private fun decodeSampled(path: String): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > THUMBNAIL_LONG_EDGE_PX) {
        sample *= 2
    }
    BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
        ?.asImageBitmap()
}.getOrNull()

/** 缩略图长边上限（px）：够看清画面，又不至于多张同时解码爆内存。 */
private const val THUMBNAIL_LONG_EDGE_PX = 320
