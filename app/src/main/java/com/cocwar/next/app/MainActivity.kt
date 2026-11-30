package com.cocwar.next.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.platform.capture.CaptureNotification
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 唯一 Activity：只负责主题偏好接线与导航壳，不承载业务逻辑。
 *
 * 主题在 Activity 根节点解析（而不是每个屏幕各自解析），保证深浅色切换时整窗一致；
 * 主题偏好是 UI 偏好、不进备份（PRD 7.8）。
 *
 * 另外承担一个入口职责：截屏完成通知（PRD FR-11.7）点在通知上会带
 * [CaptureNotification.EXTRA_BATCH_ID] 回到这里，由导航壳直达导入页并预选该批次。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    /**
     * 待消费的截图批次 id。
     *
     * 通知点击可能发生在冷启动（onCreate）或应用已在后台（onNewIntent），
     * 两条路都写这里；导航壳消费后清空，避免重组或旋屏重复跳转。
     */
    private val pendingCaptureBatchId = MutableStateFlow<String?>(null)
    private val pendingCaptureBatchKind = MutableStateFlow<String?>(null)

    private val captureBatchId: StateFlow<String?> = pendingCaptureBatchId.asStateFlow()
    private val captureBatchKind: StateFlow<String?> = pendingCaptureBatchKind.asStateFlow()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingCaptureBatchId.value = intent.captureBatchId()
        pendingCaptureBatchKind.value = intent.captureBatchKind()
        setContent {
            val themeMode by settingsDataStore.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val batchId by captureBatchId.collectAsStateWithLifecycle()
            val batchKind by captureBatchKind.collectAsStateWithLifecycle()
            CocWarToolTheme(themeMode = themeMode) {
                WarToolApp(
                    entryBatchId = batchId,
                    entryBatchKind = batchKind,
                    onEntryBatchConsumed = {
                        // 消费即抹掉 Intent 里的 extra：否则同一次启动内旋屏重建会再跳一次导入页。
                        intent?.removeExtra(CaptureNotification.EXTRA_BATCH_ID)
                        intent?.removeExtra(CaptureNotification.EXTRA_BATCH_KIND)
                        pendingCaptureBatchId.value = null
                        pendingCaptureBatchKind.value = null
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingCaptureBatchId.value = intent.captureBatchId()
        pendingCaptureBatchKind.value = intent.captureBatchKind()
    }
}

/**
 * FR-11.7：截屏完成通知点进来时带的批次 id。
 *
 * 空白值按「没带」处理：宁可停在战报列表，也不要跳到一个空导入页。
 */
private fun android.content.Intent?.captureBatchId(): String? = this
    ?.getStringExtra(CaptureNotification.EXTRA_BATCH_ID)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }

private fun android.content.Intent?.captureBatchKind(): String? = this
    ?.getStringExtra(CaptureNotification.EXTRA_BATCH_KIND)
    ?.trim()
    ?.takeIf { it.isNotEmpty() }