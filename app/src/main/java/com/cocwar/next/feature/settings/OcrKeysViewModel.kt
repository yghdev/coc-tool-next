package com.cocwar.next.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.R
import com.cocwar.next.core.platform.ocr.OcrEngineKind
import com.cocwar.next.core.platform.ocr.OcrKeyStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** 设置页在线识别 Key 的状态：只暴露「是否已配置」，明文 Key 永不出 [OcrKeyStore]。 */
data class OcrKeysUiState(
    val dashscopeConfigured: Boolean = false,
    val deepseekConfigured: Boolean = false,
)

/**
 * 在线识别 Key 管理的 ViewModel（v3.5 FR-7）。
 *
 * Key 的加密与落盘全部在 [OcrKeyStore]；本类只做状态流转发与保存/清除动作。
 */
@HiltViewModel
class OcrKeysViewModel @Inject constructor(
    private val keyStore: OcrKeyStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(OcrKeysUiState())
    val uiState: StateFlow<OcrKeysUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                keyStore.observeConfigured(OcrEngineKind.DASHSCOPE),
                keyStore.observeConfigured(OcrEngineKind.DEEPSEEK),
            ) { dashscope, deepseek ->
                OcrKeysUiState(dashscopeConfigured = dashscope, deepseekConfigured = deepseek)
            }.collect { _uiState.value = it }
        }
    }

    /**
     * 保存一个引擎的 Key。结果通过回调上抛：成功 [onSaved]、失败 [onError]
     * （参数为提示文案的资源 id），由界面层解析字符串。
     */
    fun save(
        kind: OcrEngineKind,
        key: String,
        onSaved: () -> Unit,
        onError: (Int) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching { keyStore.save(kind, key) }.fold(
                onSuccess = { onSaved() },
                onFailure = { onError(R.string.ocr_key_save_failed) },
            )
        }
    }

    /** 清除一个引擎的 Key；清除总能成功（不存在时是幂等空操作）。 */
    fun clear(kind: OcrEngineKind, onCleared: () -> Unit) {
        viewModelScope.launch {
            keyStore.clear(kind)
            onCleared()
        }
    }
}
