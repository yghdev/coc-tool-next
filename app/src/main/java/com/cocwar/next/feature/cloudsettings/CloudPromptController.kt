package com.cocwar.next.feature.cloudsettings

import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudPromptSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 提示词编辑/保存专用控制器。
 *
 * 从 ViewModel 拆出，避免一个类同时承担「供应商 CRUD + 模型发现 + 探测 + 提示词」四件事；
 * 依赖都是构造函数注入的回调/Flow，不直接持有 ViewModel。
 */
internal class CloudPromptController(
    private val configRepository: CloudConfigRepository,
    private val scope: CoroutineScope,
    private val controls: MutableStateFlow<CloudSettingsControls>,
    private val currentContent: () -> CloudSettingsUiState.Content?,
    private val sendMessage: (CloudSettingsMessage) -> Unit,
) {

    fun onWarPromptChange(value: String) = updateDraft { it.copy(warPrompt = value) }

    fun onRosterPromptChange(value: String) = updateDraft { it.copy(rosterPrompt = value) }

    fun onIncludeRosterChange(enabled: Boolean) = updateDraft { it.copy(includeRoster = enabled) }

    fun onAppendOutputContractChange(enabled: Boolean) =
        updateDraft { it.copy(appendOutputContract = enabled) }

    fun onAutoCropChange(enabled: Boolean) = updateDraft { it.copy(autoCrop = enabled) }

    fun restoreDefaultPrompts() {
        controls.update { it.copy(promptDraft = PromptEditor.from(CloudPromptSettings())) }
    }

    fun savePrompts() {
        val editor = currentPromptEditor() ?: return
        val settings = editor.toSettings()
        if (settings == null) {
            sendMessage(CloudSettingsMessage.PromptBlank)
            return
        }
        if (controls.value.savingPrompt) return
        controls.update { it.copy(savingPrompt = true) }
        scope.launch {
            try {
                configRepository.savePromptSettings(settings)
                controls.update { it.copy(promptDraft = null) }
                sendMessage(CloudSettingsMessage.PromptSaved)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                sendMessage(CloudSettingsMessage.OperationFailed(e.message))
            } finally {
                controls.update { it.copy(savingPrompt = false) }
            }
        }
    }

    private fun updateDraft(transform: (PromptEditor) -> PromptEditor) {
        val current = currentPromptEditor() ?: return
        controls.update { it.copy(promptDraft = transform(current)) }
    }

    /** 以 controls 里的未保存草稿为准（同步最新），没有改动时回退到仓库值。 */
    private fun currentPromptEditor(): PromptEditor? =
        controls.value.promptDraft ?: currentContent()?.promptEditor
}
