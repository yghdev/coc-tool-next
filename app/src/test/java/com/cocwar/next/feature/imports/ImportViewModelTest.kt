package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.LeagueMonthFullException
import com.cocwar.next.domain.repository.WarEventValidationException
import com.cocwar.next.domain.rule.war.WarAggregateRules
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入页 ViewModel：通道 → 解析 → 预览 → 保存（PRD FR-1.2 / 1.3 / 1.4 / 1.6 / 1.8）。
 *
 * 全部用真解析器与真匹配器，只有仓库是假的；断言的是「保存请求里到底写了什么」。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportViewModelTest : ImportViewModelTestBase() {

    @Test
    fun `解析成功进入预览且行序与槽位正确`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel()

        val preview = parseToPreview(viewModel, WAR_CSV)

        assertEquals(WarType.WAR, (viewModel.state.value as ImportUiState.Preview).type)
        assertEquals(listOf(1, 2, 3), preview.rows.map { it.rank })
        assertEquals(3, preview.rows.size)
        assertTrue(preview.rows.all { it.attacks.size == 2 })
    }

    @Test
    fun `看不清计数并在保存时归零丢弃对手序号`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        val preview = parseToPreview(viewModel, UNCLEAR_CSV)
        assertEquals(3, preview.unclearCount)

        viewModel.onRequestSave()
        advanceUntilIdle()

        val row = importRepository.lastRequest.rows.single()
        assertEquals(0, row.totalStars)
        assertEquals(0, row.attacks[0].destruction)
        assertNull(row.attacks[0].opponentRank)
        assertEquals(50, row.attacks[1].destruction)
        assertEquals(3, row.attacks[1].opponentRank)
    }

    @Test
    fun `切换类型后按新类型重新解析槽位`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel()

        parseToPreview(viewModel, DUAL_TYPE_CSV)
        assertTrue(viewModel.previewData().rows.all { it.attacks.size == 2 })

        viewModel.onTypeSelected(WarType.LEAGUE)
        advanceUntilIdle()

        val state = viewModel.state.value as ImportUiState.Preview
        assertEquals(WarType.LEAGUE, state.type)
        assertTrue(state.data.rows.all { it.attacks.size == 1 })
    }

    @Test
    fun `联赛满 7 场时禁止保存并给出失败类型`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository(leagueCount = 7)
        val viewModel = createImportViewModel(importRepository = importRepository)

        val preview = parseToPreview(viewModel, LEAGUE_CSV, type = WarType.LEAGUE)
        assertTrue(preview.leagueFull)

        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals(0, importRepository.commitCalls)
        val failure = (viewModel.state.value as ImportUiState.Preview).data.saveFailure
        assertTrue(failure is ImportFailure.LeagueMonthFull)
    }

    @Test
    fun `保存请求字段按契约折叠`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            candidates = listOf(candidateProfile(5, "甲")),
            importRepository = importRepository,
        )

        val preview = parseToPreview(viewModel, "甲,1,-1,-1,60,-1,7")
        viewModel.onRequestSave()
        advanceUntilIdle()

        val request = importRepository.lastRequest
        assertEquals(WarType.WAR, request.type)
        assertNull(request.name)
        assertEquals(FIXED_NOW, request.createdAt)
        assertEquals(preview.draft.createdAt, request.createdAt)

        val row = request.rows.single()
        assertEquals(1, row.rank)
        assertEquals("甲", row.rawName)
        assertEquals("甲", row.playerName)
        assertEquals(0, row.totalStars)
        assertEquals(LinkStatus.CONFIRMED, row.linkStatus)
        assertEquals(ImportIdentityChoice.Existing(5), row.identity)
        assertEquals(2, row.attacks.size)
        assertEquals(0, row.attacks[0].destruction)
        assertNull(row.attacks[0].opponentRank)
        assertEquals(60, row.attacks[1].destruction)
        assertEquals(7, row.attacks[1].opponentRank)
    }

    @Test
    fun `识别产出的联赛CSV 能解析并保存为单槽位`() = runTest(mainDispatcher) {
        // 端到端回归锁：OCR 通道（ocr-kit）对缺失的第 2 刀写 -1，旧解析器整份拒绝，
        // 真机上就是「联赛战报导不进来」。
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        val preview = parseToPreview(viewModel, LEAGUE_OCR_CSV, type = WarType.LEAGUE)
        assertEquals(2, preview.rows.size)
        assertTrue(preview.rows.all { it.attacks.size == 1 })

        viewModel.onRequestSave()
        advanceUntilIdle()

        val request = importRepository.lastRequest
        assertEquals(WarType.LEAGUE, request.type)
        assertEquals(listOf(50, 100), request.rows.map { it.attacks.single().destruction })
        assertEquals(listOf(7, 9), request.rows.map { it.attacks.single().opponentRank })
    }

    @Test
    fun `联赛保存只有一个进攻槽位`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, LEAGUE_CSV, type = WarType.LEAGUE)
        viewModel.onRequestSave()
        advanceUntilIdle()

        val request = importRepository.lastRequest
        assertEquals(WarType.LEAGUE, request.type)
        val attack = request.rows.single().attacks.single()
        assertEquals(1, attack.order)
        assertEquals(50, attack.destruction)
    }

    @Test
    fun `重复点击保存只提交一次`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals(1, importRepository.commitCalls)
        assertTrue(viewModel.state.value is ImportUiState.Saving)
    }

    @Test
    fun `保存时联赛已满异常展示且不回滚预览`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository(
            failure = LeagueMonthFullException(year = 2026, month = 11),
        )
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        val data = (viewModel.state.value as ImportUiState.Preview).data
        assertTrue(data.saveFailure is ImportFailure.LeagueMonthFull)
        assertTrue(data.leagueFull)
        assertEquals(1, data.rows.size)
        assertEquals(1, importRepository.commitCalls)
    }

    @Test
    fun `保存校验异常携带逐条原因`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository(
            failure = WarEventValidationException(
                listOf(WarAggregateRules.Violation(isError = true, message = "本场展示名重复")),
            ),
        )
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, "甲,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        val failure = (viewModel.state.value as ImportUiState.Preview).data.saveFailure
        assertTrue(failure is ImportFailure.Validation)
        assertEquals(listOf("本场展示名重复"), (failure as ImportFailure.Validation).messages)
    }

    @Test
    fun `提示词注入在册名字并支持两种模板`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel(
            roster = listOf(
                rosterMember(1, "阿强", Role.LEADER),
                rosterMember(2, "小美"),
            ),
        )

        viewModel.onLoadPrompt(PromptKind.WAR_REPORT)
        advanceUntilIdle()
        val warPrompt = viewModel.prompt.value
        assertNotNull(warPrompt)
        assertEquals(2, warPrompt!!.injectedCount)
        assertTrue(warPrompt.text.contains("阿强"))

        viewModel.onLoadPrompt(PromptKind.ROSTER)
        advanceUntilIdle()
        val rosterPrompt = viewModel.prompt.value
        assertNotNull(rosterPrompt)
        assertEquals(PromptKind.ROSTER, rosterPrompt!!.kind)
        assertTrue(rosterPrompt.text.contains("小美"))

        viewModel.onDismissPrompt()
        assertNull(viewModel.prompt.value)
    }

    @Test
    fun `疑似重复导入时先提示且不写库`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            importRepository = importRepository,
            eventSignatures = listOf(
                EventSignature(
                    eventId = "old-evt",
                    eventName = "0260101",
                    type = WarType.WAR,
                    createdAt = FIXED_NOW,
                    memberRawNames = setOf("余味", "阿强", "小花"),
                ),
            ),
        )

        parseToPreview(viewModel, WAR_CSV)
        viewModel.onRequestSave()
        advanceUntilIdle()

        val warning = (viewModel.state.value as ImportUiState.Preview).data.duplicateWarning
        assertNotNull(warning)
        assertEquals("old-evt", warning!!.eventId)
        assertEquals(100, warning.overlapPercent)
        assertEquals(0, importRepository.commitCalls)
    }

    @Test
    fun `确认仍然新建后继续保存一次`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            importRepository = importRepository,
            eventSignatures = listOf(
                EventSignature("old-evt", "0260101", WarType.WAR, FIXED_NOW, setOf("余味", "阿强", "小花")),
            ),
        )

        parseToPreview(viewModel, WAR_CSV)
        viewModel.onRequestSave()
        advanceUntilIdle()
        viewModel.onDuplicateConfirmed()
        advanceUntilIdle()

        assertEquals(1, importRepository.commitCalls)
        assertNotNull(importRepository.lastRequest)
    }

    @Test
    fun `取消重复导入提示后不写库且保留预览`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            importRepository = importRepository,
            eventSignatures = listOf(
                EventSignature("old-evt", "0260101", WarType.WAR, FIXED_NOW, setOf("余味", "阿强", "小花")),
            ),
        )

        parseToPreview(viewModel, WAR_CSV)
        viewModel.onRequestSave()
        advanceUntilIdle()
        viewModel.onDuplicateCancelled()

        assertEquals(0, importRepository.commitCalls)
        val state = viewModel.state.value as ImportUiState.Preview
        assertNull(state.data.duplicateWarning)
        assertEquals(3, state.data.rows.size)
    }

    @Test
    fun `不同类型或不同日的已有场次不触发提示`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            importRepository = importRepository,
            eventSignatures = listOf(
                EventSignature("league-evt", "1260101", WarType.LEAGUE, FIXED_NOW, setOf("余味", "阿强", "小花")),
                EventSignature("old-evt", "0260101", WarType.WAR, FIXED_NOW - 2L * 24 * 60 * 60 * 1000, setOf("余味", "阿强", "小花")),
            ),
        )

        parseToPreview(viewModel, WAR_CSV)
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals(1, importRepository.commitCalls)
    }
}
