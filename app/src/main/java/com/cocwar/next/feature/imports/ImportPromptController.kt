package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.prompt.ImportPromptBuilder
import com.cocwar.next.domain.imports.ImportPromptContext
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.RosterRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 提示词入口的加载器（PRD FR-1.9 / 9.1 / 9.2 / 9.3）。
 *
 * 名单来自 `RosterRepository.observeRoster().first()`，按「职位等级 → sortOrder」取前 60 个
 * 注入（FR-9.3）；两种提示词由 [ImportPromptBuilder] 纯字符串拼装。
 * 弹层开关属于界面状态，但「点开时现取名单」放在这里，避免 ViewModel 继续膨胀。
 */
internal class ImportPromptController(
    private val rosterRepository: RosterRepository,
    private val scope: CoroutineScope,
    private val currentType: () -> WarType,
) {

    private val _state = MutableStateFlow<ImportPromptUi?>(null)
    val state: StateFlow<ImportPromptUi?> = _state.asStateFlow()

    private var token: Int = 0

    fun load(kind: PromptKind) {
        val requestToken = ++token
        _state.value = ImportPromptUi(kind = kind, text = "", injectedCount = 0, loading = true)
        scope.launch {
            try {
                val prompt = build(kind)
                if (requestToken == token) {
                    _state.value = ImportPromptUi(
                        kind = kind,
                        text = prompt.text,
                        injectedCount = prompt.injectedCount,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (requestToken == token) _state.value = null
            }
        }
    }

    /**
     * 直接取提示词文本（不弹层）。
     *
     * 用途：分享截图给外部 AI 时把提示词自动带上；与弹层里的文案必须同源，
     * 否则用户复制到/分享到的内容会与界面展示不一致。
     */
    suspend fun text(kind: PromptKind): String = build(kind).text

    private suspend fun build(kind: PromptKind): PromptText {
        val roster = rosterRepository.observeRoster().first()
        val names = roster
            .sortedWith(compareBy({ it.entry.role.order }, { it.entry.sortOrder }))
            .map { it.member.canonicalName }
            .take(MAX_PROMPT_NAMES)
        val context = ImportPromptContext(type = currentType(), rosterNames = names)
        val text = when (kind) {
            PromptKind.WAR_REPORT -> ImportPromptBuilder.warReportPrompt(context)
            PromptKind.ROSTER -> ImportPromptBuilder.rosterPrompt(context)
        }
        return PromptText(text = text, injectedCount = names.size)
    }

    private data class PromptText(val text: String, val injectedCount: Int)

    fun dismiss() {
        token++
        _state.value = null
    }

    private companion object {
        /** PRD FR-9.3：名单注入最多 60 个名字。 */
        const val MAX_PROMPT_NAMES = 60
    }
}
