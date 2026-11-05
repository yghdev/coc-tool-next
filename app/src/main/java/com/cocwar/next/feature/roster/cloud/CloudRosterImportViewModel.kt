package com.cocwar.next.feature.roster.cloud

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportErrorKind
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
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
import kotlinx.coroutines.flow.first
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
                val profile = resolveActiveProfile()
                if (profile == null) {
                    _state.value = error(CloudImportErrorKind.NO_PROFILE)
                    return@launch
                }
                if (!configRepository.hasApiKey(profile.id)) {
                    _state.value = error(CloudImportErrorKind.NO_API_KEY)
                    return@launch
                }
                val settings = configRepository.observePromptSettings().first()
                val rosterNameCount = if (settings.includeRoster) {
                    rosterRepository.observeRoster().first().size.coerceAtMost(ROSTER_NAME_LIMIT)
                } else {
                    0
                }
                _state.value = CloudRosterImportUiState.Confirming(
                    CloudRosterSelection(
                        uris = uris,
                        profile = profile,
                        promptSettings = settings,
                        rosterNameCount = rosterNameCount,
                    ),
                )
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

    private suspend fun resolveActiveProfile(): CloudProviderProfile? {
        val activeProfileId = configRepository.observeActiveProfileId().first() ?: return null
        return configRepository.getProfile(activeProfileId)
    }

    private fun error(kind: CloudImportErrorKind): CloudRosterImportUiState.Error =
        CloudRosterImportUiState.Error(CloudImportError(kind))

    private companion object {
        /** 与提示词注入上限一致（PRD FR-9.3）：隐私弹层只报会真正注入的数量。 */
        const val ROSTER_NAME_LIMIT = 60
    }
}
