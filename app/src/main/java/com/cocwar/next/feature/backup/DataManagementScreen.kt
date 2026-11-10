package com.cocwar.next.feature.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.BuildConfig
import com.cocwar.next.R
import com.cocwar.next.core.ui.components.AppTopBar
import com.cocwar.next.core.ui.theme.LocalSpacing
import com.cocwar.next.core.ui.theme.pageHorizontalPadding

/**
 * 数据管理页（PRD FR-8.1 / 8.2 / 8.3 / 8.8）。
 *
 * 这一层只接线 Android 部分：SAF 导出/导入选择器、Snackbar、导航回调；
 * 所有备份逻辑在 [DataManagementViewModel]，所有可见内容在无状态的
 * [DataManagementContent]（便于 Compose 渲染测试）。
 *
 * @param onNavigateBack 返回设置页（导航由 app/ 层集成）
 */
@Composable
fun DataManagementScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DataManagementViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val page by viewModel.page.collectAsStateWithLifecycle()
    val lastExport by viewModel.lastExport.collectAsStateWithLifecycle()
    val localEventCount by viewModel.localEventCount.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val reminder by viewModel.reminder.collectAsStateWithLifecycle()
    val csvExportInProgress by viewModel.csvExportInProgress.collectAsStateWithLifecycle()
    val storageInfo by viewModel.storageInfo.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewModel.onExportTargetReady(
                openOutput = { context.contentResolver.openOutputStream(uri) },
                appVersion = BuildConfig.VERSION_NAME,
            )
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.onImportFileReady(
                openInput = { context.contentResolver.openInputStream(uri) },
            )
        }
    }
    // 全量 CSV 导出：SAF 建文件，MIME 用 text/csv；真正的格式化/写流在 ViewModel。
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        if (uri != null) {
            viewModel.exportAllCsv(
                openOutput = { context.contentResolver.openOutputStream(uri) },
            )
        }
    }

    val snackbarText = message?.let { backupUserMessageText(it) }
    LaunchedEffect(snackbarText) {
        if (snackbarText != null) {
            snackbarHostState.showSnackbar(snackbarText)
            viewModel.onMessageShown()
        }
    }

    DataManagementContent(
        uiState = DataManagementUiState(
            page = page,
            lastExport = lastExport,
            localEventCount = localEventCount,
            reminder = reminder,
            csvExportInProgress = csvExportInProgress,
            storageInfo = storageInfo,
        ),
        snackbarHostState = snackbarHostState,
        actions = DataManagementActions(
            onNavigateBack = onNavigateBack,
            onExport = {
                exportLauncher.launch(BackupFileNames.suggestedExportFileName(System.currentTimeMillis()))
            },
            onImport = {
                // 只按 zip MIME 过滤：部分 ROM 的 */* 会落到「图片/音频/视频/文档」分类，
                // zip 不属于任何分类而不可见；BackupReader 仍按内容做防御式校验。
                importLauncher.launch(arrayOf("application/zip"))
            },
            onToggleAdopt = viewModel::onToggleAdoptBackup,
            onConfirmImport = viewModel::onConfirmImport,
            onRequestClearImport = viewModel::onRequestClearImport,
            onClearTextChange = viewModel::onClearConfirmTextChange,
            onConfirmClearImport = viewModel::onConfirmClearImport,
            onDismissClearImport = viewModel::onDismissClearImport,
            onBackToOverview = viewModel::onBackToOverview,
            onConfirmSkipAnomalies = viewModel::onConfirmSkipAnomalies,
            onCancelSkipAnomalies = viewModel::onCancelSkipAnomalies,
            onExportCsv = {
                csvExportLauncher.launch(
                    CsvExportFileNames.suggestedFileName(System.currentTimeMillis()),
                )
            },
        ),
        modifier = modifier,
    )
}

/** 数据管理页的全部交互回调；内容层保持无状态，便于测试。 */
internal data class DataManagementActions(
    val onNavigateBack: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onToggleAdopt: (String) -> Unit = {},
    val onConfirmImport: () -> Unit = {},
    val onRequestClearImport: () -> Unit = {},
    val onClearTextChange: (String) -> Unit = {},
    val onConfirmClearImport: () -> Unit = {},
    val onDismissClearImport: () -> Unit = {},
    val onBackToOverview: () -> Unit = {},
    val onConfirmSkipAnomalies: () -> Unit = {},
    val onCancelSkipAnomalies: () -> Unit = {},
    val onExportCsv: () -> Unit = {},
)

/** 无状态内容层：页面态与动作都由上层驱动。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DataManagementContent(
    uiState: DataManagementUiState,
    actions: DataManagementActions,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    var moreMenuOpen by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            AppTopBar(
                title = stringResource(R.string.backup_management_title),
                onNavigateBack = actions.onNavigateBack,
                backContentDescription = stringResource(R.string.nav_back),
                actions = {
                    if (uiState.page is BackupPage.Preview) {
                        Box {
                            IconButton(onClick = { moreMenuOpen = true }) {
                                Icon(
                                    imageVector = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.backup_more_actions),
                                )
                            }
                            DropdownMenu(
                                expanded = moreMenuOpen,
                                onDismissRequest = { moreMenuOpen = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(text = stringResource(R.string.backup_clear_menu)) },
                                    onClick = {
                                        moreMenuOpen = false
                                        actions.onRequestClearImport()
                                    },
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { contentPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
        Column(modifier = contentModifier) {
            // 流程页共用一条步骤指示；概览页是入口，本身不占步骤。
            BackupStepTrail(
                page = uiState.page,
                modifier = Modifier.padding(
                    horizontal = pageHorizontalPadding(LocalConfiguration.current.screenWidthDp),
                    vertical = LocalSpacing.current.x2,
                ),
            )
            Box(modifier = Modifier.weight(1f)) {
                when (val page = uiState.page) {
                    BackupPage.Overview -> DataManagementOverviewPane(
                        state = uiState,
                        onExport = actions.onExport,
                        onImport = actions.onImport,
                        onExportCsv = actions.onExportCsv,
                        modifier = Modifier.fillMaxSize(),
                    )

                    BackupPage.Exporting -> BackupLoadingPane(
                        text = stringResource(R.string.backup_exporting),
                        modifier = Modifier.fillMaxSize(),
                    )

                    BackupPage.ImportParsing -> BackupLoadingPane(
                        text = stringResource(R.string.backup_import_reading),
                        modifier = Modifier.fillMaxSize(),
                    )

                    is BackupPage.SkipConfirm -> BackupSkipConfirmPane(
                        page = page,
                        onConfirm = actions.onConfirmSkipAnomalies,
                        onCancel = actions.onCancelSkipAnomalies,
                        modifier = Modifier.fillMaxSize(),
                    )

                    is BackupPage.Preview -> BackupImportPreviewPane(
                        page = page,
                        onToggleAdopt = actions.onToggleAdopt,
                        onConfirmImport = actions.onConfirmImport,
                        onCancel = actions.onBackToOverview,
                        modifier = Modifier.fillMaxSize(),
                    )

                    BackupPage.Importing -> BackupLoadingPane(
                        text = stringResource(R.string.backup_importing),
                        modifier = Modifier.fillMaxSize(),
                    )

                    is BackupPage.Result -> BackupResultPane(
                        result = page.result,
                        onDone = actions.onBackToOverview,
                        modifier = Modifier.fillMaxSize(),
                    )

                    is BackupPage.Failure -> BackupFailurePane(
                        failure = page.failure,
                        onBack = actions.onBackToOverview,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }

    val preview = uiState.page as? BackupPage.Preview
    if (preview != null) {
        val clearDialog = preview.clearImport
        if (clearDialog != null) {
            ClearImportDialog(
                dialog = clearDialog,
                localEventCount = preview.localEventCount,
                onTextChange = actions.onClearTextChange,
                onConfirm = actions.onConfirmClearImport,
                onDismiss = actions.onDismissClearImport,
            )
        }
    }
}
