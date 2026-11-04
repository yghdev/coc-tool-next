package com.cocwar.next.feature.eventdetail

import app.cash.turbine.test
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.repository.MemberAlreadyInEventException
import com.cocwar.next.domain.repository.WarMemberNameConflictException
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.stats.OpponentRelation
import com.cocwar.next.domain.rule.stats.SingleEventStats
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 战报详情 ViewModel 单测（FR-3.1 ~ FR-3.5 / FR-1.10）。
 *
 * 用 fake Repository + Flow 验证状态组装与操作转发；不渲染 Compose。
 * 期望值来自 PRD 6.3 公式，而非历史实现。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EventDetailViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // ------------------------------------------------------------------
    // 状态组装
    // ------------------------------------------------------------------

    @Test
    fun `loads Loading first then Content with all FR-3-2 stats`() = runTest(dispatcher) {
        val environment = TestEnvironment()

        environment.viewModel.state.test {
            assertEquals(EventDetailUiState.Loading, awaitItem())
            environment.viewModel.load(EVENT_ID)
            val content = awaitItem() as EventDetailUiState.Content
            assertEquals(expectedStats(), content.stats)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `member rows follow rank order even if repository order is shuffled`() = runTest(dispatcher) {
        val shuffledDetail = sampleDetail().let { detail -> detail.copy(members = detail.members.reversed()) }
        val content = TestEnvironment(detail = shuffledDetail).viewModel.loadContent()

        assertEquals(listOf(1, 2, 3), content.rows.map { it.warMember.rank })
        assertEquals(listOf("余味", "余味2", "阿丙"), content.rows.map { it.warMember.playerName })
    }

    @Test
    fun `display role follows roster and falls back to snapshot when departed`() = runTest(dispatcher) {
        val content = TestEnvironment().viewModel.loadContent()

        // 在册职位覆盖快照：rank1 快照是首领，在册是长老。
        assertEquals(com.cocwar.next.domain.model.Role.ELDER, content.rows[0].displayRole)
        // 已离队（不在花名册）回退到场上快照。
        assertEquals(com.cocwar.next.domain.model.Role.MEMBER, content.rows[1].displayRole)
        assertEquals(com.cocwar.next.domain.model.Role.MEMBER, content.rows[2].displayRole)
    }

    @Test
    fun `attack slots expose destruction relation and missing slot`() = runTest(dispatcher) {
        val content = TestEnvironment().viewModel.loadContent()

        val firstRow = content.rows[0]
        assertEquals(2, firstRow.attacks.size)
        assertEquals(100, firstRow.attacks[0].attack?.destruction)
        assertEquals(OpponentRelation.SAME_POSITION, firstRow.attacks[0].relation)
        assertTrue(firstRow.attacks[0].isPersisted)
        assertEquals(0, firstRow.attacks[1].attack?.destruction)
        assertEquals(null, firstRow.attacks[1].relation)

        val secondRow = content.rows[1]
        // 对手序号 4 > 本人 rank 2 → 下位。
        assertEquals(OpponentRelation.DOWN_POSITION, secondRow.attacks[0].relation)
        // 库里没有第 2 槽的进攻行时，仍按空刀展示且不可编辑。
        assertEquals(null, secondRow.attacks[1].attack)
        assertTrue(!secondRow.attacks[1].isPersisted)
    }

    @Test
    fun `out of position and unrecorded opponent rank relations`() = runTest(dispatcher) {
        val outOfPosition = TestEnvironment(
            detail = singleMemberDetail(rank = 3, destruction = 50, opponentRank = 1),
        ).viewModel.loadContent()
        assertEquals(OpponentRelation.OUT_OF_POSITION, outOfPosition.rows.single().attacks[0].relation)

        // 未记录对手序号按对位处理（PRD FR-3.3）。
        val samePosition = TestEnvironment(
            detail = singleMemberDetail(rank = 1, destruction = 50, opponentRank = null),
        ).viewModel.loadContent()
        assertEquals(OpponentRelation.SAME_POSITION, samePosition.rows.single().attacks[0].relation)
    }

    @Test
    fun `pending count and candidate members are exposed`() = runTest(dispatcher) {
        val content = TestEnvironment().viewModel.loadContent()

        assertEquals(1, content.pendingCount)
        assertEquals(4, content.allMembers.size)
        assertTrue(content.allMembers.any { it.id == 40L })
    }

    @Test
    fun `empty attackers are sorted by rank and empty when everyone attacked`() = runTest(dispatcher) {
        val content = TestEnvironment().viewModel.loadContent()
        assertEquals(listOf(EmptyAttacker(rank = 3, memberName = "阿丙")), content.emptyAttackers)

        val allAttacked = TestEnvironment(
            detail = singleMemberDetail(rank = 1, destruction = 60, opponentRank = 1),
        ).viewModel.loadContent()
        assertTrue(allAttacked.emptyAttackers.isEmpty())
    }

    @Test
    fun `missing event produces NotFound`() = runTest(dispatcher) {
        val viewModel = TestEnvironment(detail = null).viewModel
        viewModel.load(EVENT_ID)

        val state = viewModel.state.first { it is EventDetailUiState.NotFound }
        assertEquals(EventDetailUiState.NotFound, state)
    }

    // ------------------------------------------------------------------
    // 头部操作
    // ------------------------------------------------------------------

    @Test
    fun `rename event trims name and forwards to repository`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.renameEvent("  新战报  ")
        advanceUntilIdle()

        assertEquals(listOf(EVENT_ID to "新战报"), environment.warEventRepository.renameEventCalls)
    }

    @Test
    fun `blank event name is rejected without repository call`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.renameEvent("   ")
        advanceUntilIdle()

        assertTrue(environment.warEventRepository.renameEventCalls.isEmpty())
        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.BlankEventName),
            environment.viewModel.events.first(),
        )
    }

    @Test
    fun `date change keeps time of day in UTC+8`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.updateEventDate(LocalDate.of(2026, 10, 15))
        advanceUntilIdle()

        val expectedMillis = LocalDate.of(2026, 10, 15)
            .atTime(18, 30)
            .atOffset(MonthWindow.OFFSET)
            .toInstant()
            .toEpochMilli()
        assertEquals(
            listOf(EVENT_ID to expectedMillis),
            environment.warEventRepository.updateEventDateCalls,
        )
    }

    // ------------------------------------------------------------------
    // 成员 / 进攻编辑
    // ------------------------------------------------------------------

    @Test
    fun `attack update forwards destruction and opponent rank`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.updateAttack(attackId = 1003, destruction = 80, opponentRank = 7)
        advanceUntilIdle()

        assertEquals(
            listOf(UpdateAttackCall(attackId = 1003, destruction = 80, opponentRank = 7)),
            environment.warEventRepository.updateAttackCalls,
        )
    }

    @Test
    fun `invalid attack input is rejected without repository call`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.updateAttack(attackId = 1003, destruction = 101, opponentRank = null)
        advanceUntilIdle()
        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.InvalidDestruction),
            environment.viewModel.events.first(),
        )

        environment.viewModel.updateAttack(attackId = 1003, destruction = 50, opponentRank = 51)
        advanceUntilIdle()
        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.InvalidOpponentRank),
            environment.viewModel.events.first(),
        )

        environment.viewModel.updateAttack(attackId = 0, destruction = 50, opponentRank = null)
        advanceUntilIdle()
        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.AttackNotPersisted),
            environment.viewModel.events.first(),
        )

        assertTrue(environment.warEventRepository.updateAttackCalls.isEmpty())
    }

    @Test
    fun `rename member conflict surfaces the conflicting name`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.warEventRepository.renameWarMemberError = WarMemberNameConflictException("余味2")
        environment.viewModel.loadContent()

        environment.viewModel.renameWarMember(warMemberId = 102, newName = "余味2")
        advanceUntilIdle()

        assertTrue(environment.warEventRepository.renameWarMemberCalls.isEmpty())
        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.MemberNameConflict("余味2")),
            environment.viewModel.events.first(),
        )
    }

    @Test
    fun `rename member trims name and forwards to repository`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.renameWarMember(warMemberId = 102, newName = "  余味三  ")
        advanceUntilIdle()

        assertEquals(
            listOf(102L to "余味三"),
            environment.warEventRepository.renameWarMemberCalls,
        )
    }

    // ------------------------------------------------------------------
    // 身份纠正与撤销
    // ------------------------------------------------------------------

    @Test
    fun `identity correction emits snapshot and undo restores memberId and link status`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.viewModel.loadContent()

        environment.viewModel.correctIdentity(warMemberId = 102, targetMemberId = 40)
        advanceUntilIdle()

        val corrected = environment.viewModel.events.first() as EventDetailUiEvent.IdentityCorrected
        assertEquals("丁", corrected.targetName)
        assertEquals(
            IdentitySnapshot(
                warMemberId = 102,
                memberId = 20,
                linkStatus = LinkStatus.PENDING,
            ),
            corrected.snapshot,
        )
        assertEquals(
            listOf(IdentityCall(warMemberId = 102, targetMemberId = 40, linkStatus = LinkStatus.CONFIRMED)),
            environment.warEventRepository.identityCalls,
        )

        environment.viewModel.undoIdentityCorrection(corrected.snapshot)
        advanceUntilIdle()

        assertEquals(
            listOf(
                IdentityCall(warMemberId = 102, targetMemberId = 40, linkStatus = LinkStatus.CONFIRMED),
                IdentityCall(warMemberId = 102, targetMemberId = 20, linkStatus = LinkStatus.PENDING),
            ),
            environment.warEventRepository.identityCalls,
        )
        assertEquals(EventDetailUiEvent.IdentityUndone, environment.viewModel.events.first())
    }

    @Test
    fun `identity correction to a member already in the event emits an error`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.warEventRepository.identityError = MemberAlreadyInEventException(30)
        environment.viewModel.loadContent()

        environment.viewModel.correctIdentity(warMemberId = 102, targetMemberId = 30)
        advanceUntilIdle()

        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.MemberAlreadyInEvent("阿丙")),
            environment.viewModel.events.first(),
        )
    }

    // ------------------------------------------------------------------
    // 失败韧性
    // ------------------------------------------------------------------

    @Test
    fun `repository failure becomes an error event instead of a crash`() = runTest(dispatcher) {
        val environment = TestEnvironment()
        environment.warEventRepository.operationError = IllegalStateException("disk full")
        environment.viewModel.loadContent()

        environment.viewModel.renameEvent("新战报")
        advanceUntilIdle()

        assertEquals(
            EventDetailUiEvent.Error(EventDetailError.OperationFailed("disk full")),
            environment.viewModel.events.first(),
        )
    }

    private suspend fun EventDetailViewModel.loadContent(
        eventId: String = EVENT_ID,
    ): EventDetailUiState.Content {
        load(eventId)
        return state.first { it is EventDetailUiState.Content } as EventDetailUiState.Content
    }

    /** PRD 6.3 公式手算：3 人，2 人出刀、1 人空刀；2 次已用进攻（100、50），其中 1 次三星；成员星数合计 5。 */
    private fun expectedStats(): SingleEventStats = SingleEventStats(
        memberCount = 3,
        attackedMemberCount = 2,
        emptyAttackMemberCount = 1,
        usedAttackCount = 2,
        theoreticalSlotCount = 6,
        threeStarCount = 1,
        threeStarRate = 1.0 / 2.0,
        averageDestruction = (100 + 50).toDouble() / 2.0,
        participationRate = 2.0 / 6.0,
        memberStarsSum = 3 + 2 + 0,
    )
}
