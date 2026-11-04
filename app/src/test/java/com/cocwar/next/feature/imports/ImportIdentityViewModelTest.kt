package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入页身份三分支（PRD FR-1.5 三档闸门 / FR-1.10 可见与可纠正）：
 * 默认选择、手动改选、新成员改名、保存前确认、切类型保留用户改过的选择。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportIdentityViewModelTest : ImportViewModelTestBase() {

    @Test
    fun `三档相似度闸门给出正确的默认身份选择`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel(candidates = GATE_CANDIDATES)

        val rows = parseToPreview(viewModel, GATE_CSV).rows

        assertEquals(IdentityMatchGate.EXACT_UNIQUE, rows[0].match.gate)
        val exact = rows[0].identity as RowIdentityChoice.UseExisting
        assertEquals(1L, exact.memberId)
        assertEquals(LinkStatus.CONFIRMED, exact.linkStatus)

        assertEquals(IdentityMatchGate.FUZZY_AUTO, rows[1].match.gate)
        val fuzzyAuto = rows[1].identity as RowIdentityChoice.UseExisting
        assertEquals(2L, fuzzyAuto.memberId)
        assertEquals(LinkStatus.PENDING, fuzzyAuto.linkStatus)

        assertEquals(IdentityMatchGate.FUZZY_CONFIRM, rows[2].match.gate)
        val newMember = rows[2].identity as RowIdentityChoice.CreateNew
        assertEquals("Siriusx", newMember.canonicalName)
        assertNotNull(rows[2].match.bestSuggestion)

        assertEquals(IdentityMatchGate.NO_MATCH, rows[3].match.gate)
        assertTrue(rows[3].identity is RowIdentityChoice.CreateNew)
    }

    @Test
    fun `同名多候选按顺序预选并标记待确认`() = runTest(mainDispatcher) {
        val candidates = listOf(
            candidateProfile(11, "余味", sortOrder = 1024),
            candidateProfile(12, "余味", sortOrder = 2048),
        )
        val viewModel = createImportViewModel(candidates = candidates)

        val rows = parseToPreview(viewModel, "余味,1,3,80\n余味,2,2,70").rows

        assertEquals("余味", rows[0].playerName)
        assertEquals("余味1", rows[1].playerName)
        assertEquals(11L, (rows[0].identity as RowIdentityChoice.UseExisting).memberId)
        assertEquals(LinkStatus.PENDING, (rows[0].identity as RowIdentityChoice.UseExisting).linkStatus)
        assertEquals(12L, (rows[1].identity as RowIdentityChoice.UseExisting).memberId)
    }

    @Test
    fun `手动从在册名单选择已有成员且禁止重复关联`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            candidates = listOf(candidateProfile(9, "老李", role = Role.ELDER)),
            importRepository = importRepository,
        )

        parseToPreview(viewModel, "新来的,1,3,80\n另一个人,2,2,70")
        assertTrue(viewModel.previewData().rows.all { it.identity is RowIdentityChoice.CreateNew })

        viewModel.onSelectExistingMember(1, 9)
        advanceUntilIdle()
        assertEquals(
            RowIdentityChoice.UseExisting(9, "老李", LinkStatus.CONFIRMED),
            viewModel.previewData().rows[0].identity,
        )

        // 同一个身份已被第 1 行占用 → 第 2 行选择必须被忽略（同一场不能出现两次，PRD 4.6.3）
        viewModel.onSelectExistingMember(2, 9)
        advanceUntilIdle()
        assertTrue(viewModel.previewData().rows[1].identity is RowIdentityChoice.CreateNew)

        viewModel.onRequestSave()
        advanceUntilIdle()

        val request = importRepository.lastRequest
        assertEquals(ImportIdentityChoice.Existing(9), request.rows[0].identity)
        assertEquals(Role.ELDER, request.rows[0].roleSnapshot)
        assertEquals(ImportIdentityChoice.New("另一个人"), request.rows[1].identity)
    }

    @Test
    fun `新成员可以改名且保存使用确认后的名字`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(importRepository = importRepository)

        parseToPreview(viewModel, "路人甲,1,3,80")
        viewModel.onCreateNewMember(1, "阿强")
        advanceUntilIdle()

        val identity = viewModel.previewData().rows.single().identity as RowIdentityChoice.CreateNew
        assertEquals("阿强", identity.canonicalName)

        viewModel.onRequestSave()
        advanceUntilIdle()

        val row = importRepository.lastRequest.rows.single()
        assertEquals(ImportIdentityChoice.New("阿强"), row.identity)
        // 本场展示名仍是消歧后的原始名，不被新建身份的名字覆盖（PRD 4.6.1）
        assertEquals("路人甲", row.playerName)
        assertEquals("路人甲", row.rawName)
    }

    @Test
    fun `新建成员名字为空时忽略不修改`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel()

        parseToPreview(viewModel, "路人甲,1,3,80")
        viewModel.onCreateNewMember(1, "   ")
        advanceUntilIdle()

        val identity = viewModel.previewData().rows.single().identity as RowIdentityChoice.CreateNew
        assertEquals("路人甲", identity.canonicalName)
    }

    @Test
    fun `相似 0_5 到 0_6 的行保存前必须确认且默认保留新成员`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            candidates = listOf(candidateProfile(3, "Sirzzzx")),
            importRepository = importRepository,
        )

        parseToPreview(viewModel, "Siriusx,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        assertEquals(0, importRepository.commitCalls)
        assertNotNull(viewModel.previewData().fuzzyConfirm)

        viewModel.onFuzzyConfirmed(mapOf(1 to false))
        advanceUntilIdle()

        assertEquals(1, importRepository.commitCalls)
        assertEquals(
            ImportIdentityChoice.New("Siriusx"),
            importRepository.lastRequest.rows.single().identity,
        )
    }

    @Test
    fun `保存前确认可以选择并入建议身份`() = runTest(mainDispatcher) {
        val importRepository = FakeWarImportRepository()
        val viewModel = createImportViewModel(
            candidates = listOf(candidateProfile(3, "Sirzzzx")),
            importRepository = importRepository,
        )

        parseToPreview(viewModel, "Siriusx,1,3,80")
        viewModel.onRequestSave()
        advanceUntilIdle()

        viewModel.onFuzzyConfirmed(mapOf(1 to true))
        advanceUntilIdle()

        val row = importRepository.lastRequest.rows.single()
        assertEquals(ImportIdentityChoice.Existing(3), row.identity)
        assertEquals(LinkStatus.CONFIRMED, row.linkStatus)
    }

    @Test
    fun `切换类型重新解析时保留用户改过的身份选择`() = runTest(mainDispatcher) {
        val viewModel = createImportViewModel(
            candidates = listOf(candidateProfile(7, "老李", role = Role.ELDER)),
        )

        parseToPreview(viewModel, "新来的,1,3,80\n另一个人,2,2,70")
        viewModel.onSelectExistingMember(1, 7)
        advanceUntilIdle()

        viewModel.onTypeSelected(WarType.WAR)
        viewModel.onTypeSelected(WarType.LEAGUE)
        advanceUntilIdle()

        assertEquals(
            RowIdentityChoice.UseExisting(7, "老李", LinkStatus.CONFIRMED),
            viewModel.previewData().rows[0].identity,
        )
    }
}
