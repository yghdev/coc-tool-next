package com.cocwar.next.feature.gallery

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.LoadingState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 分组全屏查看：同一批滚动截屏可以左右翻页。
 *
 * 图库缩略图点开后进入沉浸查看：只保留统一的 [AppTopBar]（标题 + 关闭 + 页码），
 * 图片按 `Fit` 铺满剩余区域，不叠加任何白色卡片或描边。
 *
 * 为什么按组翻页：滚动截屏一次产出多张，用户核对时是「从上往下」连续看的；
 * 只给单张会把同一批图割裂成互不相关的条目。
 */
@Composable
internal fun FullScreenImage(
    paths: List<String>,
    startIndex: Int,
    capturedAtMillis: Long,
    onDismiss: () -> Unit,
) {
    if (paths.isEmpty()) return
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, paths.lastIndex),
    ) { paths.size }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            // 看图用中性深底托住截图：浅色主题的暖砂底会让图片边缘「发脏」，也会拉低对比。
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            topBar = {
                AppTopBar(
                    title = formatCapturedAt(capturedAtMillis),
                    onNavigateBack = onDismiss,
                    backContentDescription = stringResource(R.string.gallery_close),
                    // 顶栏与深底同色，图片区不出现一条亮色横条。
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                    actions = {
                        Text(
                            text = stringResource(
                                R.string.gallery_viewer_position,
                                pagerState.currentPage + 1,
                                paths.size,
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    },
                )
            },
        ) { contentPadding ->
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
            ) { page ->
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ScreenshotPage(path = paths[page])
                }
            }
        }
    }
}

/** 单页图片解码；解码完成前显示统一加载态，不闪白屏。 */
@Composable
private fun ScreenshotPage(path: String) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        LoadingState(message = stringResource(R.string.gallery_loading))
    }
}

/** 截图时间按固定东八区展示，与全局时间口径一致。 */
internal fun formatCapturedAt(millis: Long): String = CAPTURED_AT_FORMAT.format(
    Instant.ofEpochMilli(millis).atZone(ZoneId.of("Asia/Shanghai")),
)

/** 文件大小：B / KB / MB，1 位小数。 */
internal fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private val CAPTURED_AT_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
