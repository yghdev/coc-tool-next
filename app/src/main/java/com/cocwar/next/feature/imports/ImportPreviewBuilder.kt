package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.ImportIssueSeverity
import com.cocwar.next.domain.imports.identity.ImportIdentityMatcher
import com.cocwar.next.domain.imports.parse.CsvImportParser
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarImportRepository
import com.cocwar.next.domain.rule.identity.PlayerNameDisambiguator
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.scope.MonthWindow
import kotlinx.coroutines.flow.first

/**
 * 导入预览装配（PRD FR-1.1 / 1.2 / 1.5 / 1.7）。
 *
 * 把「CSV 文本 → 可保存的预览数据」这段装配逻辑从 [ImportViewModel] 里剥出来：
 * 解析 → 同名消歧 → 身份匹配 → 查同月已录战报名 → 装配 [ImportPreviewData]。
 *
 * 只读、不写库、不碰 UI 状态；成功或阻断性错误都以 [Outcome] 返回，
 * 由 ViewModel 决定放进哪种 [ImportUiState]。
 */
internal class ImportPreviewBuilder(
    private val memberRepository: MemberRepository,
    private val warEventRepository: WarEventRepository,
    private val warImportRepository: WarImportRepository,
) {

    /** 装配结果：要么是一份可保存的预览，要么是阻断性错误文案。 */
    sealed interface Outcome {
        data class Ready(val data: ImportPreviewData) : Outcome
        data class Failed(val messages: List<String>) : Outcome
    }

    /**
     * @param previous 重新解析时复用上一份预览（保留草稿创建时间与用户已做的修正）
     */
    suspend fun build(
        text: String,
        type: WarType,
        previous: ImportPreviewData?,
        createdAt: Long,
    ): Outcome {
        val result = CsvImportParser.parse(text, type, createdAt)
        val draft = result.draft
        if (draft == null) {
            val messages = result.issues
                .filter { it.severity == ImportIssueSeverity.ERROR }
                .map { it.message }
            return Outcome.Failed(messages)
        }

        val rawNames = draft.rows.map { it.rawName }
        val playerNames = PlayerNameDisambiguator.disambiguate(rawNames)
        val candidates = memberRepository.getIdentityCandidates()
        val matches = ImportIdentityMatcher.match(rawNames, candidates)
        val rows = ImportPreviewAssembler.buildRows(draft, playerNames, matches, previous)

        val month = MonthWindow.yearMonthOf(createdAt)
        val leagueCount = if (type == WarType.LEAGUE) {
            warImportRepository.countLeagueEventsInMonth(createdAt)
        } else {
            0
        }
        val existingNames = warEventRepository
            .observeEventsInMonth(month.year, month.month)
            .first()
            .map { it.name }

        return Outcome.Ready(
            ImportPreviewData(
                draft = draft,
                rows = rows,
                candidates = candidates,
                warnings = (draft.warnings + result.warnings.map { it.message }).distinct(),
                unclearCount = draft.unclearCellCount,
                leagueFull = type == WarType.LEAGUE && leagueCount >= WarNaming.LEAGUE_MAX_SEQUENCE,
                nextNameHint = ImportPreviewAssembler.nextNameHint(type, month, existingNames, leagueCount),
            ),
        )
    }
}
