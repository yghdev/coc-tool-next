package com.cocwar.next.feature.imports

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.R
import com.cocwar.next.core.platform.PlatformEntryPoint
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotKindBackfill
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import com.cocwar.next.core.platform.ocr.OcrEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * 导入页（PRD FR-1.1 五段式）：通道 → 解析 → 预览 → 确认 → 保存。
 *
 * 这一层只做 Android 接线：剪贴板、SAF 文件选择、提示词复制与分享、导航回调；
 * 所有业务判断在 [ImportViewModel]，所有可见内容在无状态的 [ImportContent]。
 *
 * v3.5 起（FR-7）截图模式有两条路：整批分享给**外部 AI**（拿回 CSV 粘贴），
 * 或「在 App 内识别」——云端 OCR 直出 CSV 文本，回填输入框后复用既有解析链路。
 *
 * @param onNavigateBack 离开导入页（M1 导航由 Lead 在 app/ 层集成）
 * @param onImported 保存成功，回传新战报 id（跳详情/列表由调用方决定）
 * @param presetBatchId 从截屏完成通知进来时要预选的批次（PRD FR-11.7）；null = 跟最新一批走
 */
@Composable
fun ImportScreen(
    onNavigateBack: () -> Unit,
    onImported: (eventId: String) -> Unit,
    modifier: Modifier = Modifier,
    presetBatchId: String? = null,
    /** 查看本次上传行溯源图（PRD FR-7.7）；null = 未接线，不显示入口。 */
    onOpenTrace: ((batchId: String) -> Unit)? = null,
    viewModel: ImportViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val prompt by viewModel.prompt.collectAsStateWithLifecycle()
    val importMode by viewModel.importMode.collectAsStateWithLifecycle()
    val importedBatches by viewModel.importedBatches.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val gallery = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotGallery()
    }
    val screenshotIndexRepository = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, PlatformEntryPoint::class.java)
            .screenshotIndexRepository()
    }
    var galleryEntries by remember { mutableStateOf(emptyList<ScreenshotEntry>()) }
    var screenshotKinds by remember { mutableStateOf(emptyMap<String, ScreenshotKind>()) }
    var batchDialogVisible by remember { mutableStateOf(false) }
    /** 换材料时显式选中的批次；null 表示「跟最新一批走」。 */
    var selectedBatchId by rememberSaveable { mutableStateOf<String?>(null) }
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // v3.5 FR-7：「在 App 内识别」协作者——同一画面作用域，离开导入页即随作用域取消。
    val ocrEntryPoint = remember(context) {
        EntryPointAccessors.fromApplication(context.applicationContext, OcrEntryPoint::class.java)
    }
    val recognitionController = remember(context) {
        ImportRecognitionController(
            engine = ocrEntryPoint.ocrEngine(),
            gallery = gallery,
            rosterRepository = ocrEntryPoint.rosterRepository(),
            scope = scope,
            onFinished = viewModel::onRecognitionFinished,
        )
    }
    val recognition by recognitionController.state.collectAsStateWithLifecycle()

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

    // 截图材料：进页面、切模式、从游戏/通知回来时都刷新图库；批次按整批展示。
    suspend fun refreshScreenshotGallery() {
        val entries = runCatching { withContext(Dispatchers.IO) { gallery.list() } }.getOrNull() ?: return
        galleryEntries = entries
        screenshotKinds = runCatching {
            ScreenshotKindBackfill.ensureKinds(entries, gallery, screenshotIndexRepository)
        }.getOrElse {
            runCatching { screenshotIndexRepository.observeAll().first() }
                .getOrDefault(emptyList()).associate { it.batchId to it.kind }
        }
        // 图库变化后重读「已导入批次」：选择器禁用与材料卡默认选中都依赖它（阶段3B）。
        viewModel.refreshImportedBatches()
    }
    LaunchedEffect(importMode) { refreshScreenshotGallery() }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) scope.launch { refreshScreenshotGallery() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val screenshotBatches = remember(galleryEntries, screenshotKinds) {
        toBatches(
            entries = galleryEntries,
            pathOf = { fileName -> gallery.absolutePath(fileName) },
            kindOf = { groupId -> screenshotKinds[groupId] },
            includeKind = ScreenshotKind.WAR,
        )
    }
    val importedGroupIds = importedBatches.keys
    val selectedBatch = resolveSelectedBatch(screenshotBatches, selectedBatchId, importedGroupIds)
    val materialEmpty = screenshotMaterialEmpty(screenshotBatches, importedBatches)
    val isLatestBatch = selectedBatch != null &&
        screenshotBatches.firstOrNull()?.groupId == selectedBatch.groupId

    // FR-11.7：从「截屏完成」通知进来 → 临时切到截图模式并预选该批次。
    // 只改内存里的模式、不写用户偏好：下次普通进入仍用用户上次选的模式。
    LaunchedEffect(presetBatchId) {
        val batchId = presetBatchId ?: return@LaunchedEffect
        viewModel.forceImportMode(ImportMode.SCREENSHOT)
        selectedBatchId = batchId
    }

    // 截图模式下，材料卡展示的那一批就是本场材料来源：保存时据此写 source_batch_id，
    // 并把溯源长图绑到这场战报（PRD FR-7.7）。
    // 之前只认通知带来的 presetBatchId，普通进入时批次来源一直是 null，
    // 于是「查看上传行」入口在详情页永远不出现——真机就是这样漏掉的。
    // 回落由 resolveSelectedBatch 负责：它给出的一定是「存在且未导入」的批次。
    LaunchedEffect(importMode, selectedBatch?.groupId) {
        if (importMode != ImportMode.SCREENSHOT) return@LaunchedEffect
        viewModel.onSourceBatchSelected(selectedBatch?.groupId)
    }

    LaunchedEffect(viewModel) {
        viewModel.imported.collect { eventId -> onImported(eventId) }
    }

    BackHandler(enabled = state is ImportUiState.Preview || state is ImportUiState.Saving) {
        if (state is ImportUiState.Preview) viewModel.onBackToInput()
    }

    Box(modifier = modifier.fillMaxSize()) {
        ImportContent(
            state = state,
            importMode = importMode,
            onImportModeChange = viewModel::setImportMode,
            prompt = prompt,
            snackbarHostState = snackbarHostState,
            modifier = Modifier.fillMaxSize(),
            onNavigateBack = onNavigateBack,
            onBackToInput = viewModel::onBackToInput,
            onCsvTextChange = viewModel::onCsvTextChange,
            onTypeSelected = viewModel::onTypeSelected,
            onParseClicked = viewModel::onParseClicked,
            onPasteClipboard = {
                // 回程粘贴先分类（spec 7.7.7）：提示词/非 CSV 用一句人话说明，不丢给解析器。
                scope.launch {
                    val clipboardResult = runCatching { clipboard.getText()?.text }
                    if (clipboardResult.isFailure) {
                        viewModel.onClipboardUnavailable()
                        return@launch
                    }
                    val text = clipboardResult.getOrNull()
                    if (text.isNullOrBlank()) {
                        viewModel.onClipboardEmpty()
                        return@launch
                    }
                    val promptText = viewModel.buildPromptText(PromptKind.WAR_REPORT)
                    when (val kind = classifyClipboard(text, promptText)) {
                        is ClipboardPasteKind.Prompt -> snackbarHostState.showSnackbar(
                            context.getString(R.string.imports_paste_is_prompt),
                        )

                        is ClipboardPasteKind.NotCsv -> snackbarHostState.showSnackbar(
                            context.getString(R.string.imports_paste_not_csv),
                        )

                        is ClipboardPasteKind.Csv -> {
                            viewModel.onClipboardLoaded(kind.text)
                        }
                    }
                }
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
            screenshotBatch = selectedBatch,
            isLatestBatch = isLatestBatch,
            materialEmpty = materialEmpty,
            recognition = recognition,
            onRecognize = {
                // 对当前选中的整批截图发起云端识别；没有材料时按钮已置灰。
                selectedBatch?.let { target ->
                    // PRD FR-7.7：批次 id 一起传进去，识别成功时据此落溯源图。
                    recognitionController.start(target.fileNames, target.groupId)
                }
            },
            onChangeBatch = { batchDialogVisible = true },
            // PRD FR-7.7：只有截图来源的预览才有溯源图；批次 id 取当前选中项。
            onOpenTrace = onOpenTrace?.let { open ->
                selectedBatch?.let { batch -> { open(batch.groupId) } }
            },
        )

        if (batchDialogVisible) {
            ScreenshotBatchPickerDialog(
                batches = screenshotBatches,
                selectedGroupId = selectedBatch?.groupId,
                importedBatches = importedBatches,
                onSelect = { groupId ->
                    selectedBatchId = groupId
                    // 换材料即换批次来源：保存时写进 source_batch_id（阶段3B）。
                    viewModel.onSourceBatchSelected(groupId)
                    batchDialogVisible = false
                },
                onDismiss = { batchDialogVisible = false },
            )
        }
    }
}