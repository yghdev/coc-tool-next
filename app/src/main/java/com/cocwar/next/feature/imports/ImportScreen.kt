package com.cocwar.next.feature.imports

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.ui.res.stringResource
import com.cocwar.next.core.platform.PlatformEntryPoint
import dagger.hilt.android.EntryPointAccessors
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.feature.imports.cloud.CloudImportOverlays
import com.cocwar.next.feature.imports.cloud.CloudImportUiState
import com.cocwar.next.feature.imports.cloud.CloudImportViewModel
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import com.cocwar.next.feature.imports.cloud.cloudImportErrorText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 导入页（PRD FR-1.1 五段式）：通道 → 解析 → 预览 → 确认 → 保存。
 *
 * 这一层只做 Android 接线：剪贴板、SAF 文件选择、提示词复制、导航回调；
 * 所有业务判断在 [ImportViewModel]，所有可见内容在无状态的 [ImportContent]。
 *
 * @param onNavigateBack 离开导入页（M1 导航由 Lead 在 app/ 层集成）
 * @param onImported 保存成功，回传新战报 id（跳详情/列表由调用方决定）
 * @param onOpenCloudSettings 去「云端 OCR 设置」；默认空实现，导航由 app/ 层注入
 */
@Composable
fun ImportScreen(
    onNavigateBack: () -> Unit,
    onImported: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenCloudSettings: () -> Unit = {},
    viewModel: ImportViewModel = hiltViewModel(),
    cloudViewModel: CloudImportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val cloudState by cloudViewModel.state.collectAsStateWithLifecycle()
    val cloudSourceImages by cloudViewModel.sourceImages.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val gallery = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotGallery()
    }
    var galleryEntries by remember { mutableStateOf(emptyList<ScreenshotEntry>()) }
    var galleryDialogVisible by remember { mutableStateOf(false) }
    var galleryPurpose by remember { mutableStateOf(ScreenshotPickerPurpose.CLOUD_OCR) }
    var sourceDialogVisible by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ImportFileReader.read(context.contentResolver, uri)
            }
            when (result) {
                is ImportFileRead.Success -> viewModel.onFileLoaded(result.fileName, result.text)
                ImportFileRead.Failure -> viewModel.onFileLoadFailed()
            }
        }
    }

    // M4 云端通道：相册多选（≤9 张）→ 隐私确认 → 识别 → CSV 交给原导入链路。
    // FR-11.4：选一张截图交给外部 AI（分享面板），与云端识别是两条独立路径。
    val shareGateway = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            PlatformEntryPoint::class.java,
        ).shareGateway()
    }
    val shareChooserTitle = stringResource(R.string.imports_share_chooser_title)
    val shareFailedText = stringResource(R.string.imports_share_failed)
    /**
     * 分享一组截图给外部 AI：EXTRA_TEXT 带上战报提示词，同时写入剪贴板。
     *
     * 为什么同时复制到剪贴板：不是所有外部 AI 应用都读取 EXTRA_TEXT，
     * 剪贴板是唯一在各家 App 都可靠的兜底；用户点一下输入框粘贴即可。
     */
    fun shareScreenshots(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val prompt = viewModel.buildPromptText(PromptKind.WAR_REPORT)
            prompt?.takeIf { it.isNotBlank() }?.let { clipboard.setText(AnnotatedString(it)) }
            val shared = shareGateway.shareImages(
                uris = uris,
                mimeType = "image/*",
                text = prompt,
                chooserTitle = shareChooserTitle,
            )
            snackbarHostState.showSnackbar(
                if (shared) {
                    context.getString(R.string.imports_share_prompt_injected, uris.size)
                } else {
                    shareFailedText
                },
            )
        }
    }

    val sharePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        // FR-11.4：从系统相册选 1 张交给外部 AI，同样自动带上提示词。
        if (uri != null) shareScreenshots(listOf(uri))
    }

    val cloudPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_CLOUD_IMAGES),
    ) { uris ->
        if (uris.isNotEmpty()) cloudViewModel.onImagesSelected(uris, state.type)
    }

    LaunchedEffect(viewModel) {
        viewModel.imported.collect { eventId -> onImported(eventId) }
    }

    LaunchedEffect(cloudViewModel) {
        cloudViewModel.csv.collect { csv ->
            // 成功即回到现有 CSV 通道：文本 + 解析，后续预览/身份/保存完全复用。
            viewModel.onCsvTextChange(csv)
            viewModel.onParseClicked()
            // 把服务端耗时摆到界面上：慢的时候用户能立刻看出是模型还是网络的问题。
            cloudViewModel.lastTiming.value?.let { timing ->
                if (timing.elapsedMs > 0) {
                    snackbarHostState.showSnackbar(
                        context.getString(
                            R.string.imports_cloud_done_timing,
                            String.format(java.util.Locale.ROOT, "%.1f", timing.elapsedMs / 1000.0),
                            timing.imageCount,
                        ),
                    )
                }
            }
        }
    }

    val cloudErrorText = (cloudState as? CloudImportUiState.Error)
        ?.error
        ?.takeIf { !it.needsSettings }
        ?.let { cloudImportErrorText(it) }
    LaunchedEffect(cloudErrorText) {
        if (cloudErrorText != null) {
            snackbarHostState.showSnackbar(cloudErrorText)
            cloudViewModel.onErrorDismissed()
        }
    }

    BackHandler(enabled = state is ImportUiState.Preview || state is ImportUiState.Saving) {
        if (state is ImportUiState.Preview) viewModel.onBackToInput()
    }

    Box(modifier = modifier.fillMaxSize()) {
        ImportContent(
            state = state,
            prompt = prompt,
            snackbarHostState = snackbarHostState,
            modifier = Modifier.fillMaxSize(),
            onNavigateBack = onNavigateBack,
            onBackToInput = viewModel::onBackToInput,
            onCsvTextChange = viewModel::onCsvTextChange,
            onTypeSelected = viewModel::onTypeSelected,
            onParseClicked = viewModel::onParseClicked,
            onPasteClipboard = {
                val clipboardResult = runCatching { clipboard.getText()?.text }
                clipboardResult.fold(
                    onSuccess = { text ->
                        if (text.isNullOrBlank()) {
                            viewModel.onClipboardEmpty()
                        } else {
                            viewModel.onClipboardLoaded(text)
                        }
                    },
                    onFailure = { viewModel.onClipboardUnavailable() },
                )
            },
            onChooseFile = {
                filePicker.launch(
                    arrayOf(
                        "text/csv",
                        "text/plain",
                        "text/comma-separated-values",
                        "application/csv",
                    ),
                )
            },
            onSave = viewModel::onRequestSave,
            onSelectSuggested = viewModel::onSelectSuggested,
            onSelectExistingMember = viewModel::onSelectExistingMember,
            onCreateNewMember = viewModel::onCreateNewMember,
            onFuzzyConfirmed = viewModel::onFuzzyConfirmed,
            onFuzzyCancelled = viewModel::onFuzzyCancelled,
            onLoadPrompt = viewModel::onLoadPrompt,
            onDismissPrompt = viewModel::onDismissPrompt,
            onDuplicateConfirmed = viewModel::onDuplicateConfirmed,
            onDuplicateCancelled = viewModel::onDuplicateCancelled,
            onCopyPrompt = { text ->
                clipboard.setText(AnnotatedString(text))
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(R.string.imports_prompt_copied))
                }
            },
            cloudBusy = cloudState.isBusy,
            sourceImages = cloudSourceImages,
            onScreenshotImport = { sourceDialogVisible = true },
        )

        if (sourceDialogVisible) {
            ScreenshotSourceDialog(
                onPickFromGallery = {
                    sourceDialogVisible = false
                    galleryPurpose = ScreenshotPickerPurpose.CLOUD_OCR
                    scope.launch {
                        galleryEntries = withContext(Dispatchers.IO) { gallery.list() }
                        galleryDialogVisible = true
                    }
                },
                onPickFromAlbum = {
                    sourceDialogVisible = false
                    cloudPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onShareToExternal = {
                    // 从截图图库按「滚动截屏批次」选一组，自动带上提示词分享出去。
                    sourceDialogVisible = false
                    galleryPurpose = ScreenshotPickerPurpose.SHARE_TO_AI
                    scope.launch {
                        galleryEntries = withContext(Dispatchers.IO) { gallery.list() }
                        galleryDialogVisible = true
                    }
                },
                onShareFromAlbum = {
                    sourceDialogVisible = false
                    sharePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onDismiss = { sourceDialogVisible = false },
            )
        }

        if (galleryDialogVisible) {
            ScreenshotPickerDialog(
                entries = galleryEntries,
                maxSelection = MAX_CLOUD_IMAGES,
                purpose = galleryPurpose,
                onConfirm = { fileNames ->
                    galleryDialogVisible = false
                    scope.launch {
                        val uris = withContext(Dispatchers.IO) {
                            gallery.urisOf(fileNames)
                        }
                        if (uris.isEmpty()) return@launch
                        if (galleryPurpose == ScreenshotPickerPurpose.SHARE_TO_AI) {
                            shareScreenshots(uris)
                        } else {
                            cloudViewModel.onImagesSelected(uris, state.type)
                        }
                    }
                },
                onPickFromAlbum = if (galleryPurpose == ScreenshotPickerPurpose.SHARE_TO_AI) {
                    {
                        galleryDialogVisible = false
                        sharePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    }
                } else {
                    null
                },
                onDismiss = { galleryDialogVisible = false },
            )
        }

        CloudImportOverlays(
            state = cloudState,
            onPrivacyConfirm = cloudViewModel::onPrivacyConfirmed,
            onPrivacyCancel = cloudViewModel::onPrivacyCancelled,
            onOpenCloudSettings = {
                cloudViewModel.onErrorDismissed()
                onOpenCloudSettings()
            },
            onErrorDismiss = cloudViewModel::onErrorDismissed,
        )
    }
}
