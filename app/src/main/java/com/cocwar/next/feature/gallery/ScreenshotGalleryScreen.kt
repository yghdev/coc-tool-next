package com.cocwar.next.feature.gallery

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.platform.PlatformEntryPoint
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGroup
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.components.EmptyState
import com.cocwar.next.core.ui.components.ErrorState
import com.cocwar.next.core.ui.components.LoadingState
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalCocWarSizes
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding
import com.cocwar.next.domain.capture.ScreenshotKind
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 截图图库（PRD FR-11.5）：截完能在这里找到。
 *
 * 截图存放在应用私有目录，系统相册看不到——所以这个页面就是用户的唯一入口，
 * 必须能「看缩略图 / 看大图 / 删单张」。
 *
 * v2.0 处理：图库是全屏图片浏览，**不给每张图套白卡**——页面底色就是
 * `background`，缩略图直接铺在网格里（`inset` 圆角 + `x2` 间距），
 * 保持沉浸感；工具条仍用统一的 [AppTopBar]。
 */
@Composable
fun ScreenshotGalleryScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ScreenshotGalleryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // 每次回到图库都重新扫目录：新截的图不该要求用户退出重进才看到。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refresh()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    ScreenshotGalleryContent(
        state = state,
        onNavigateBack = onNavigateBack,
        onDelete = viewModel::delete,
        onChangeKind = viewModel::changeKind,
        onFilter = viewModel::setFilter,
        imagePath = viewModel::imagePath,
        modifier = modifier,
        onRetry = viewModel::refresh,
    )
}

@Composable
internal fun ScreenshotGalleryContent(
    state: ScreenshotGalleryUiState,
    onNavigateBack: () -> Unit,
    onDelete: (String) -> Unit,
    onChangeKind: (String, ScreenshotKind) -> Unit,
    onFilter: (ScreenshotKind?) -> Unit,
    imagePath: (String) -> String?,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
) {
    val spacing = LocalSpacing.current
    val horizontalPadding = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp)
    var viewing by remember { mutableStateOf<ViewingGroup?>(null) }
    val title = stringResource(R.string.gallery_title, state.entries.size)
    val groups = state.groups

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = title,
                onNavigateBack = onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
            )
        },
    ) { contentPadding ->
        when {
            state.loading -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingState(message = stringResource(R.string.gallery_loading))
            }

            state.errorMessage != null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                ErrorState(
                    title = stringResource(R.string.gallery_load_failed),
                    message = state.errorMessage,
                    onRetry = onRetry,
                )
            }

            state.entries.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    title = stringResource(R.string.gallery_empty_title),
                    description = stringResource(R.string.gallery_empty_description),
                )
            }

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(galleryColumns(LocalConfiguration.current.screenWidthDp)),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(contentPadding),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = spacing.x3,
                    bottom = spacing.x6,
                ),
                horizontalArrangement = Arrangement.spacedBy(spacing.x2),
                verticalArrangement = Arrangement.spacedBy(spacing.x2),
            ) {
                item(key = "filter", span = { GridItemSpan(maxLineSpan) }) {
                    GalleryFilterRow(filter = state.filter, onFilter = onFilter)
                }
                groups.forEach { group ->
                    item(
                        key = "group_${group.groupId}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        GalleryGroupHeader(
                            group = group,
                            kind = state.kindOf(group),
                            onChangeKind = { onChangeKind(group.groupId, it) },
                        )
                    }
                    items(items = group.entries, key = { it.fileName }) { entry ->
                        GalleryCell(
                            entry = entry,
                            onOpen = {
                                // 按分组打开：左右滑动可看本批次的上一张/下一张。
                                val paths = group.entries.mapNotNull { item ->
                                    imagePath(item.fileName)?.let { item.fileName to it }
                                }
                                val start = paths.indexOfFirst { it.first == entry.fileName }
                                    .coerceAtLeast(0)
                                if (paths.isNotEmpty()) {
                                    viewing = ViewingGroup(
                                        paths = paths.map { it.second },
                                        startIndex = start,
                                        capturedAtMillis = group.capturedAtMillis,
                                    )
                                }
                            },
                            onDelete = { onDelete(entry.fileName) },
                        )
                    }
                }
            }
        }

        viewing?.let { target ->
            FullScreenImage(
                paths = target.paths,
                startIndex = target.startIndex,
                capturedAtMillis = target.capturedAtMillis,
                onDismiss = { viewing = null },
            )
        }
    }
}

/** 打开全屏查看时锁定的分组：一次打开后可左右翻完整批。 */
private data class ViewingGroup(
    val paths: List<String>,
    val startIndex: Int,
    val capturedAtMillis: Long,
)

/** 分组标题：时间 + 「连续截屏 · 共 N 张」，单张旧图不宣称是连续截屏。 */
@Composable
private fun GalleryGroupHeader(
    group: ScreenshotGroup,
    kind: ScreenshotKind,
    onChangeKind: (ScreenshotKind) -> Unit,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = spacing.x1),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = formatCapturedAt(group.capturedAtMillis),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
            )
            Text(
                text = if (group.isSingle) {
                    stringResource(R.string.gallery_group_single)
                } else {
                    stringResource(R.string.gallery_group_summary, group.entries.size)
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
            )
        }
        KindMenu(kind = kind, onChangeKind = onChangeKind)
    }
}

/** 分组类型 chip + 改类型菜单。 */
@Composable
private fun KindMenu(kind: ScreenshotKind, onChangeKind: (ScreenshotKind) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Text(
            text = kindLabel(kind),
            style = MaterialTheme.typography.labelMedium,
            color = LocalCocWarColors.current.accent,
            modifier = Modifier
                .clip(LocalCocWarShapes.current.inset)
                .clickable { expanded = true }
                .padding(horizontal = LocalSpacing.current.x2, vertical = LocalSpacing.current.x1),
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ScreenshotKind.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(kindLabel(option)) },
                    onClick = {
                        expanded = false
                        if (option != kind) onChangeKind(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun kindLabel(kind: ScreenshotKind): String = when (kind) {
    ScreenshotKind.WAR -> stringResource(R.string.gallery_kind_war)
    ScreenshotKind.ROSTER -> stringResource(R.string.gallery_kind_roster)
    ScreenshotKind.UNKNOWN -> stringResource(R.string.gallery_kind_unknown)
}

/** 图库顶部类型筛选。 */
@Composable
private fun GalleryFilterRow(filter: ScreenshotKind?, onFilter: (ScreenshotKind?) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(LocalSpacing.current.x2),
    ) {
        FilterChip(
            selected = filter == null,
            onClick = { onFilter(null) },
            label = { Text(stringResource(R.string.gallery_filter_all)) },
        )
        ScreenshotKind.entries.forEach { kind ->
            FilterChip(
                selected = filter == kind,
                onClick = { onFilter(kind) },
                label = { Text(kindLabel(kind)) },
            )
        }
    }
}

/**
 * 网格列数：窄屏 2 列、常规 3 列、平板 4 列。
 *
 * 用列数而不是 `GridCells.Adaptive(最小宽度)`，是为了让 320dp 与 411dp
 * 的小屏都稳定落在 2/3 列，不出现「一列半张图」的尴尬。
 */
internal fun galleryColumns(screenWidthDp: Int): Int = when {
    screenWidthDp >= 600 -> 4
    screenWidthDp >= 400 -> 3
    else -> 2
}

/** 单个缩略图：图片 + 时间 + 删除；不复用白卡，保持沉浸浏览。 */
@Composable
private fun GalleryCell(
    entry: ScreenshotEntry,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val spacing = LocalSpacing.current
    val sizes = LocalCocWarSizes.current
    val colors = LocalCocWarColors.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(GALLERY_THUMBNAIL_ASPECT)
                .clip(LocalCocWarShapes.current.inset)
                .background(colors.surfaceSecondary)
                .clickable(onClick = onOpen),
        ) {
            GalleryThumbnail(fileName = entry.fileName)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatCapturedAt(entry.capturedAtMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatSize(entry.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(sizes.minTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(R.string.gallery_delete_description),
                    tint = colors.textTertiary,
                )
            }
        }
    }
}

/** 缩略图解码（按 2 的幂降采样，避免大图 OOM）；失败时留空，不弹错误。 */
@Composable
private fun GalleryThumbnail(fileName: String) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, fileName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val gallery = EntryPointAccessors.fromApplication(
                    context.applicationContext,
                    PlatformEntryPoint::class.java,
                ).screenshotGallery()
                val path = gallery.absolutePath(fileName) ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > THUMBNAIL_PX) {
                    sample *= 2
                }
                BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
                    ?.asImageBitmap()
            }.getOrNull()
        }
    }
    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** 缩略图长边上限（px）。 */
private const val THUMBNAIL_PX = 320

/** 缩略图宽高比（截图偏竖长，3:4 比正方形更容易认）。 */
private const val GALLERY_THUMBNAIL_ASPECT = 0.72f