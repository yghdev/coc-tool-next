package com.cocwar.next.feature.imports

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.SectionHeader
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 识别原图对照（UI-DESIGN-SPEC 7.7「识别结果校验页」）。
 *
 * 云端 OCR 的结果必须能回溯到原图：这里只做**查看**，不做区域定位
 * （模型未返回坐标，页面不假装能高亮某个格子）。
 *
 * - [SourceImageStrip]：预览页顶部的横向缩略图，点击进入全屏；
 * - [SourceImageViewer]：全屏原图查看（单张，左右切换），便于对照识别结果。
 *
 * 手输 CSV / 文件通道没有原图，调用方不渲染本区域。
 */
@Composable
internal fun SourceImageStrip(
    uris: List<Uri>,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uris.isEmpty()) return
    val spacing = LocalSpacing.current
    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(title = stringResource(R.string.imports_source_images_title, uris.size))
        LazyRow(
            contentPadding = PaddingValues(vertical = spacing.x2),
            horizontalArrangement = Arrangement.spacedBy(spacing.x2),
        ) {
            itemsIndexed(items = uris, key = { _, uri -> uri.toString() }) { index, uri ->
                SourceImageThumbnail(
                    uri = uri,
                    label = stringResource(R.string.imports_source_image_label, index + 1),
                    onClick = { onOpen(index) },
                )
            }
        }
        Text(
            text = stringResource(R.string.imports_source_images_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SourceImageThumbnail(
    uri: Uri,
    label: String,
    onClick: () -> Unit,
) {
    val sizes = LocalCocWarSizes.current
    val shapes = LocalCocWarShapes.current
    val spacing = LocalSpacing.current
    val context = LocalContext.current
    val bitmap by produceSourceBitmap(uri = uri, maxSide = THUMBNAIL_SIDE_PX)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = shapes.button,
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .size(width = sizes.stateIconSize + spacing.x6, height = sizes.stateIconSize)
                .clickable(onClick = onClick),
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.imports_source_image_failed),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = spacing.x1),
        )
    }
}

/**
 * 全屏原图查看：一次看一张，底栏显示「第 N / 共 M 张」并支持上一张/下一张。
 *
 * 不实现缩放：规范要求「能够对照」，缩放属于增强项；
 * 保持简单可预测，避免手势与系统返回冲突。
 */
@Composable
internal fun SourceImageViewer(
    uris: List<Uri>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    if (uris.isEmpty()) return
    // 必须是 Compose 状态：普通局部变量改了不会触发重组，「下一张」会点不动。
    var index by remember(uris, initialIndex) {
        androidx.compose.runtime.mutableIntStateOf(initialIndex.coerceIn(0, uris.lastIndex))
    }
    val spacing = LocalSpacing.current
    val bitmap by produceSourceBitmap(uri = uris[index], maxSide = VIEWER_SIDE_PX)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        // Dialog 是独立窗口，页面级 Scaffold 的 insets 传不进来（LA-01）：
        // 全屏预览必须自己避让状态栏与手势条，否则关闭按钮落进状态栏、翻页按钮被 Home Bar 压住。
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.x2, vertical = spacing.x1),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.imports_source_image_counter,
                            index + 1,
                            uris.size,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(R.string.imports_source_image_close))
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val image = bitmap
                    if (image != null) {
                        Image(
                            bitmap = image,
                            contentDescription = stringResource(
                                R.string.imports_source_image_label,
                                index + 1,
                            ),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.imports_source_image_failed),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.x2),
                    horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                ) {
                    TextButton(
                        onClick = { index = (index - 1).coerceAtLeast(0) },
                        enabled = index > 0,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                    ) {
                        Text(text = stringResource(R.string.imports_source_image_prev))
                    }
                    TextButton(
                        onClick = { index = (index + 1).coerceAtMost(uris.lastIndex) },
                        enabled = index < uris.lastIndex,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = LocalCocWarSizes.current.minTouchTarget),
                    ) {
                        Text(text = stringResource(R.string.imports_source_image_next))
                    }
                }
            }
        }
    }
}

/**
 * 按长边上限解码相册图片为 [ImageBitmap]。
 *
 * 只在 UI 线程之外做 IO；解码失败返回 null，界面显示「无法预览」而不是崩溃。
 * 采样用 `inSampleSize` 预缩，避免 4K 截图直接进内存。
 */
@Composable
private fun produceSourceBitmap(
    uri: Uri,
    maxSide: Int,
): androidx.compose.runtime.State<ImageBitmap?> {
    val context = LocalContext.current
    return produceState<ImageBitmap?>(initialValue = null, uri, maxSide) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                val longest = maxOf(bounds.outWidth, bounds.outHeight)
                if (longest <= 0) return@runCatching null
                var sample = 1
                while (longest / sample > maxSide) {
                    sample *= 2
                }
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, options)
                }
                bitmap?.asImageBitmap()
            }.getOrNull()
        }
    }
}

/** 缩略图解码长边上限（px）。 */
private const val THUMBNAIL_SIDE_PX = 320

/** 全屏查看解码长边上限（px）。 */
private const val VIEWER_SIDE_PX = 2560
