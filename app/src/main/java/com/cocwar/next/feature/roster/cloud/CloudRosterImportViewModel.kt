package com.cocwar.next.feature.roster.cloud

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportErrorKind
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.CloudImportPrecheck
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 花名册云识别 ViewModel（M4 收尾）。
 *
 * 独立于 [com.cocwar.next.feature.roster.RosterViewModel]（后者已 380+ 行）：
 * 这里只负责「配置预检 → 隐私确认 → 调识别 → 把 roster CSV 交给批量更新链路」。
 *
 * 隐私与安全：
 * - 没有 active profile 或没保存 Key 时**绝不调用识别服务**，直接提示去设置；
 * - 不接触 API Key（[CloudRosterRecognizer] 内部走 data 层的 `CloudOcrService`）；
 * - 成功只发 roster CSV，差异预览/应用完全复用现有批量更新（不新造保存链路）。
 */
@HiltViewModel
class CloudRosterImportViewModel @Inject constructor(
    private val recognizer: CloudRosterRecognizer,
    private val configRepository: CloudConfigRepository,
    private val rosterRepository: RosterRepository,
) : ViewModel() {

    /** IO 调度器：解码/压缩/网络不应占用主线程；单测替换成测试调度器。 */
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    /** 配置预检（active profile + Key + 提示词设置 + 名单规模），与战报云通道共用。 */
    private val precheck = CloudImportPrecheck(configRepository, rosterRepository)

    private val _state = MutableStateFlow<CloudRosterImportUiState>(CloudRosterImportUiState.Idle)
    val state: StateFlow<CloudRosterImportUiState> = _state.asStateFlow()

    private val _csv = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** 识别成功后的 roster CSV；界面调用 `onBatchTextChange(csv)` + `previewBatch()`。 */
    val csv: SharedFlow<String> = _csv.asSharedFlow()

    /**
     * 相册多选返回后调用：先预检配置（active profile + Key），通过后进入隐私确认。
     * 预检期间处于 Preparing，并阻止重复触发。
     */
    fun onImagesSelected(uris: List<Uri>) {
        val current = _state.value
        if (current.isBusy || current.isConfirming) return
        if (uris.isEmpty()) {
            _state.value = error(CloudImportErrorKind.EMPTY_SELECTION)
            return
        }
        if (uris.size > MAX_CLOUD_IMAGES) {
            _state.value = error(CloudImportErrorKind.TOO_MANY_IMAGES)
            return
        }
        _state.value = CloudRosterImportUiState.Preparing(CloudImportPhase.DECODING)
        viewModelScope.launch {
            try {
                when (val result = precheck.run()) {
                    is CloudImportPrecheck.Result.Rejected -> {
                        _state.value = error(result.kind)
                        return@launch
                    }

                    is CloudImportPrecheck.Result.Ready -> {
                        _state.value = CloudRosterImportUiState.Confirming(
                            CloudRosterSelection(
                                uris = uris,
                                profile = result.profile,
                                promptSettings = result.promptSettings,
                                rosterNameCount = result.rosterNameCount,
                            ),
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = CloudRosterImportUiState.Error(
                    CloudImportError(CloudImportErrorKind.UNKNOWN, e.message),
                )
            }
        }
    }

    /** 用户在隐私弹层点「上传并识别」：开始真正的识别链路。 */
    fun onPrivacyConfirmed() {
        val confirming = _state.value as? CloudRosterImportUiState.Confirming ?: return
        val selection = confirming.selection
        _state.value = CloudRosterImportUiState.Preparing(CloudImportPhase.DECODING)
        viewModelScope.launch {
            val outcome = withContext(ioDispatcher) {
                recognizer.recognize(
                    uris = selection.uris,
                    profile = selection.profile,
                    promptSettings = selection.promptSettings,
                    onPhase = { phase ->
                        _state.value = when (phase) {
                            CloudImportPhase.UPLOADING -> CloudRosterImportUiState.Uploading
                            else -> CloudRosterImportUiState.Preparing(phase)
                        }
                    },
                )
            }
            when (outcome) {
                is CloudImportOutcome.Success -> {
                    _state.value = CloudRosterImportUiState.Idle
                    _csv.emit(outcome.csv)
                }

                is CloudImportOutcome.Failure -> {
                    _state.value = CloudRosterImportUiState.Error(outcome.error)
                }
            }
        }
    }

    /** 隐私弹层取消：不上传、不写任何本地状态。 */
    fun onPrivacyCancelled() {
        if (_state.value is CloudRosterImportUiState.Confirming) {
            _state.value = CloudRosterImportUiState.Idle
        }
    }

    /** 关闭错误提示（去设置或普通失败后）。 */
    fun onErrorDismissed() {
        if (_state.value is CloudRosterImportUiState.Error) {
            _state.value = CloudRosterImportUiState.Idle
        }
    }

    private fun error(kind: CloudImportErrorKind): CloudRosterImportUiState.Error =
        CloudRosterImportUiState.Error(CloudImportError(kind))
}
