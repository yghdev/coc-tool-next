package com.cocwar.next.feature.home

import app.cash.turbine.test
import com.cocwar.next.core.platform.GameLauncher
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.StoredDataSummary
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * 首页状态流测试：只验证 ViewModel 对 domain Repository Flow 的合并，不渲染 Compose。
 *
 * 期望值来自「注入的库内计数」，即测试控制真实数据源，不使用产品里的假数据。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    // 标准调度器让「订阅 → 上游 emit」发生在测试推进调度器时，Loading 首帧可稳定断言。
    private val mainDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `emits Loading first then the real counts from repositories`() = runTest(mainDispatcher) {
        val viewModel = HomeViewModel(
            warEventRepository = FakeWarEventRepository(initialCount = 3),
            memberRepository = FakeMemberRepository(initialCount = 12),
            rosterRepository = FakeRosterRepository(initialCount = 8),
            gameLauncher = FakeGameLauncher(),
        )

        viewModel.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(
                HomeUiState.Loaded(StoredDataSummary(warEventCount = 3, memberCount = 12, rosterCount = 8)),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `reflects count changes emitted by the database flows`() = runTest(mainDispatcher) {
        val warEventRepository = FakeWarEventRepository(initialCount = 0)
        val viewModel = HomeViewModel(
            warEventRepository = warEventRepository,
            memberRepository = FakeMemberRepository(initialCount = 0),
            rosterRepository = FakeRosterRepository(initialCount = 0),
            gameLauncher = FakeGameLauncher(),
        )

        viewModel.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(
                HomeUiState.Loaded(StoredDataSummary(0, 0, 0)),
                awaitItem(),
            )

            warEventRepository.count.value = 5

            assertEquals(
                HomeUiState.Loaded(StoredDataSummary(warEventCount = 5, memberCount = 0, rosterCount = 0)),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `empty database produces an empty summary instead of an error`() = runTest(mainDispatcher) {
        val viewModel = HomeViewModel(
            warEventRepository = FakeWarEventRepository(initialCount = 0),
            memberRepository = FakeMemberRepository(initialCount = 0),
            rosterRepository = FakeRosterRepository(initialCount = 0),
            gameLauncher = FakeGameLauncher(),
        )

        viewModel.state.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val loaded = awaitItem() as HomeUiState.Loaded
            assertTrue(loaded.summary.isEmpty)
            cancelAndIgnoreRemainingEvents()
        }
    }
}

/** 只实现首页需要的计数 Flow；其余接口在本测试中不会被调用。 */
private class FakeWarEventRepository(initialCount: Int = 0) : WarEventRepository {

    val count = MutableStateFlow(initialCount)

    override fun observeEvents(): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventCount(): Flow<Int> = count

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> = flowOf(null)

    override suspend fun getByExternalKey(externalKey: String): WarEvent? = null

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        error("首页测试不写库")
    }

    override suspend fun deleteEvent(eventId: String) {
        error("首页测试不写库")
    }

    override fun observeEventsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> = flowOf(emptyList())

    override suspend fun getEventDetail(eventId: String): WarEventDetail? = null

    override suspend fun renameEvent(eventId: String, newName: String) {
        error("首页测试不写库")
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        error("首页测试不写库")
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        error("首页测试不写库")
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        error("首页测试不写库")
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        error("首页测试不写库")
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        error("首页测试不写库")
    }
}

private class FakeMemberRepository(initialCount: Int = 0) : MemberRepository {

    val count = MutableStateFlow(initialCount)

    override fun observeMembers(): Flow<List<Member>> = flowOf(emptyList())

    override fun observeMemberCount(): Flow<Int> = count

    override suspend fun getById(memberId: Long): Member? = null

    override suspend fun getByKey(key: String): Member? = null

    override suspend fun findByCanonicalName(canonicalName: String): Member? = null

    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> = emptyList()

    override suspend fun insertMember(member: Member): Member = error("首页测试不写库")

    override suspend fun deleteMember(memberId: Long) {
        error("首页测试不写库")
    }
}

private class FakeRosterRepository(initialCount: Int = 0) : RosterRepository {

    val count = MutableStateFlow(initialCount)

    override fun observeRoster(): Flow<List<RosterMember>> = flowOf(emptyList())

    override fun observeRosterCount(): Flow<Int> = count

    override suspend fun getEntry(memberId: Long): RosterEntry? = null

    override suspend fun upsertEntry(entry: RosterEntry) {
        error("首页测试不写库")
    }

    override suspend fun deleteEntry(memberId: Long) {
        error("首页测试不写库")
    }

    override suspend fun allocateNextSortOrder(): Int = 0
}

/** 游戏启动器的测试替身：首页测试只验证计数 Flow，不真正启动游戏。 */
private class FakeGameLauncher : GameLauncher {
    override fun isInstalled(): Boolean = true

    override fun launch(): Boolean = true
}
