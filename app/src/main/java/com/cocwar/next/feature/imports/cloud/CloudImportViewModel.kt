package com.cocwar.next.feature.imports.cloud

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.RosterRepository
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
 * 云端截图通道 ViewModel（M4）。
 *
 * 独立于现有 [com.cocwar.next.feature.imports.ImportViewModel]（后者已到 400 行上限）：
 * 这里只负责「配置预检 → 隐私确认 → 调识别 → 把 CSV 交给原导入链路」。
 *
 * 隐私与安全：
 * - **没有 active profile 或没保存 Key 时绝不调用识别服务**，直接提示去设置；
 * - 不接触 API Key（[CloudWarRecognizer] 内部走 data 层的 `CloudOcrService`）；
 * - 成功只发 CSV 文本，后续预览/身份/保存完全复用原链路。
 */
@HiltViewModel
class CloudImportViewModel @Inject constructor(
    private val recognizer: CloudWarRecognizer,
    private val configRepository: CloudConfigRepository,
    private val rosterRepository: RosterRepository,
) : ViewModel() {

    /** IO 调度器：解码/压缩/网络不应占用主线程；单测替换成测试调度器。 */
    internal var ioDispatcher: CoroutineDispatcher = Dispatchers.IO

    private val _state = MutableStateFlow<CloudImportUiState>(CloudImportUiState.Idle)
    val state: StateFlow<CloudImportUiState> = _state.asStateFlow()

    /** 最近一次识别耗时，供界面提示（也便于用户判断模型快慢）。 */
    private val _lastTiming = MutableStateFlow<CloudRecognizeTiming?>(null)
    val lastTiming: StateFlow<CloudRecognizeTiming?> = _lastTiming.asStateFlow()

    private val _csv = MutableSharedFlow<String>(extraBufferCapacity = 1)

    /** 识别成功后的 CSV 文本；界面调用 `ImportViewModel.onCsvTextChange + onParseClicked` 进入原预览。 */
    val csv: SharedFlow<String> = _csv.asSharedFlow()

    private val _sourceImages = MutableStateFlow<List<Uri>>(emptyList())

    /**
     * 本次识别所用的原图（spec 7.7 原图对照）。
     *
     * 只在用户确认上传后设置；导入预览据此展示原图，方便逐行核对识别结果。
     * 不参与业务数据，不写入数据库。
     */
    val sourceImages: StateFlow<List<Uri>> = _sourceImages.asStateFlow()

    /**
     * 相册多选返回后调用：先预检配置（active profile + Key），通过后进入隐私确认。
     * 预检期间处于 [CloudImportUiState.Preparing]，并阻止重复触发。
     */
    fun onImagesSelected(uris: List<Uri>, type: WarType) {
        val current = _state.value
        if (current.isBusy || current is CloudImportUiState.Confirming) return
        if (uris.isEmpty()) {
            _state.value = error(CloudImportErrorKind.EMPTY_SELECTION)
            return
        }
        if (uris.size > MAX_CLOUD_IMAGES) {
            _state.value = error(CloudImportErrorKind.TOO_MANY_IMAGES)
            return
        }
        _state.value = CloudImportUiState.Preparing(CloudImportPhase.DECODING)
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
                    rosterRepository.observeRoster().first().size
                } else {
                    0
                }
                _state.value = CloudImportUiState.Confirming(
                    CloudPendingSelection(
                        uris = uris,
                        type = type,
                        profile = profile,
                        promptSettings = settings,
                        rosterNameCount = rosterNameCount,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = CloudImportUiState.Error(
                    CloudImportError(CloudImportErrorKind.UNKNOWN, e.message),
                )
            }
        }
    }

    /** 用户在隐私弹层点「上传并识别」：开始真正的识别链路。 */
    fun onPrivacyConfirmed() {
        val confirming = _state.value as? CloudImportUiState.Confirming ?: return
        val selection = confirming.selection
        _sourceImages.value = selection.uris
        _state.value = CloudImportUiState.Preparing(CloudImportPhase.DECODING)
        viewModelScope.launch {
            val outcome = withContext(ioDispatcher) {
                recognizer.recognize(
                    uris = selection.uris,
                    type = selection.type,
                    profile = selection.profile,
                    promptSettings = selection.promptSettings,
                    onPhase = { phase ->
                        _state.value = when (phase) {
                            CloudImportPhase.UPLOADING -> CloudImportUiState.Uploading
                            else -> CloudImportUiState.Preparing(phase)
                        }
                    },
                )
            }
            when (outcome) {
                is CloudImportOutcome.Success -> {
                    _state.value = CloudImportUiState.Idle
                    _lastTiming.value = CloudRecognizeTiming(
                        elapsedMs = outcome.elapsedMs,
                        imageCount = outcome.imageCount,
                    )
                    _csv.emit(outcome.csv)
                }

                is CloudImportOutcome.Failure -> {
                    _state.value = CloudImportUiState.Error(outcome.error)
                }
            }
        }
    }

    /** 隐私弹层取消：不上传、不写任何本地状态。 */
    fun onPrivacyCancelled() {
        if (_state.value is CloudImportUiState.Confirming) {
            _state.value = CloudImportUiState.Idle
        }
    }

    /** 关闭错误提示（去设置或普通失败后）。 */
    fun onErrorDismissed() {
        if (_state.value is CloudImportUiState.Error) {
            _state.value = CloudImportUiState.Idle
        }
    }

    private suspend fun resolveActiveProfile(): CloudProviderProfile? {
        val activeProfileId = configRepository.observeActiveProfileId().first() ?: return null
        return configRepository.getProfile(activeProfileId)
    }

    private fun error(kind: CloudImportErrorKind): CloudImportUiState.Error =
        CloudImportUiState.Error(CloudImportError(kind))
}

/** 一次识别的时间与规模，用于结果提示。 */
data class CloudRecognizeTiming(
    val elapsedMs: Long,
    val imageCount: Int,
)
