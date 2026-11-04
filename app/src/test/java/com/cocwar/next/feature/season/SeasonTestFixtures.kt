package com.cocwar.next.feature.season

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.scope.MonthWindow
import com.cocwar.next.domain.rule.stats.SeasonHeroStats
import com.cocwar.next.domain.rule.stats.SeasonMemberStats
import com.cocwar.next.domain.rule.stats.SeasonRoundStats
import com.cocwar.next.domain.rule.stats.SeasonStatsData
import com.cocwar.next.domain.usecase.stats.ObserveSeasonStatsUseCase
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal const val SEASON_YEAR = 2026
internal const val SEASON_MONTH = 11

/**
 * 赛季测试 fixture：4 场联赛（第 1~4 场，不足 7 场），成员含在册与已离队。
 *
 * 手算期望（PRD 6.6）：
 * - 每场理论最大星 = 参战人数 × 3：6 / 6 / 9 / 3，合计 24；
 * - 实际总星 = 5 + 3 + 6 + 3 = 17，星数完成 = 17/24；
 * - 满场只有第 4 场（3 ≥ 3），满场率 = 1/4（分母是已录场次，不是 7）；
 * - Alpha 出战 4 / 出刀 4 / 缺阵 0 / 12 星 / 4 次三星；
 * - Beta 出战 2 / 出刀 2 / 缺阵 2 / 5 星 / 1 次三星；
 * - Gamma 出战 2 / 出刀 0 / 缺阵 2 / 0 星（已离队，不在花名册）。
 */
internal object SeasonFixture {

    private const val NAME_ALPHA = "Alpha"
    private const val NAME_BETA = "Beta"
    private const val NAME_GAMMA = "Gamma"

    private fun createdAt(round: Int): Long = LocalDate.of(SEASON_YEAR, SEASON_MONTH, round)
        .atTime(20, 0)
        .atOffset(MonthWindow.OFFSET)
        .toInstant()
        .toEpochMilli()

    private fun memberName(memberId: Long): String = when (memberId) {
        1L -> NAME_ALPHA
        2L -> NAME_BETA
        else -> NAME_GAMMA
    }

    val members: List<Member> = listOf(
        member(id = 1L, name = NAME_ALPHA),
        member(id = 2L, name = NAME_BETA),
        member(id = 3L, name = NAME_GAMMA),
    )

    /** Gamma 已离队：不在花名册，但赛季视图仍展示。 */
    val roster: List<RosterMember> = listOf(
        rosterMember(member = members[0], role = Role.LEADER),
        rosterMember(member = members[1], role = Role.MEMBER),
    )

    private fun event(round: Int, clanTotalStars: Int): WarEvent = WarEvent(
        id = "league-$round",
        externalKey = "league-$round",
        name = WarNaming.format(SEASON_YEAR, SEASON_MONTH, round, WarType.LEAGUE),
        type = WarType.LEAGUE,
        round = round,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = "0%",
        createdAt = createdAt(round),
        importedAt = createdAt(round) + 60_000L,
    )

    private fun warMemberWithAttacks(
        round: Int,
        memberId: Long,
        rank: Int,
        totalStars: Int,
        destruction: Int,
    ): WarMemberWithAttacks {
        val name = memberName(memberId)
        val warMember = WarMember(
            id = round * 10L + memberId,
            eventId = "league-$round",
            memberId = memberId,
            rawName = name,
            playerName = name,
            rank = rank,
            roleSnapshot = Role.MEMBER,
            totalStars = totalStars,
            linkStatus = LinkStatus.CONFIRMED,
        )
        return WarMemberWithAttacks(
            warMember = warMember,
            attacks = listOf(
                Attack(
                    id = round * 100L + memberId,
                    warMemberId = warMember.id,
                    order = 1,
                    destruction = destruction,
                ),
            ),
        )
    }

    val details: List<WarEventDetail> = listOf(
        WarEventDetail(
            event = event(round = 1, clanTotalStars = 5),
            members = listOf(
                warMemberWithAttacks(round = 1, memberId = 1L, rank = 1, totalStars = 3, destruction = 100),
                warMemberWithAttacks(round = 1, memberId = 2L, rank = 2, totalStars = 2, destruction = 90),
            ),
        ),
        WarEventDetail(
            event = event(round = 2, clanTotalStars = 3),
            members = listOf(
                warMemberWithAttacks(round = 2, memberId = 1L, rank = 1, totalStars = 3, destruction = 100),
                warMemberWithAttacks(round = 2, memberId = 3L, rank = 2, totalStars = 0, destruction = 0),
            ),
        ),
        WarEventDetail(
            event = event(round = 3, clanTotalStars = 6),
            members = listOf(
                warMemberWithAttacks(round = 3, memberId = 1L, rank = 1, totalStars = 3, destruction = 100),
                warMemberWithAttacks(round = 3, memberId = 2L, rank = 2, totalStars = 3, destruction = 100),
                warMemberWithAttacks(round = 3, memberId = 3L, rank = 3, totalStars = 0, destruction = 0),
            ),
        ),
        WarEventDetail(
            event = event(round = 4, clanTotalStars = 3),
            members = listOf(
                warMemberWithAttacks(round = 4, memberId = 1L, rank = 1, totalStars = 3, destruction = 100),
            ),
        ),
    )

    /** 手算期望数据，供 ViewModel 测试与 Compose 渲染测试共用；不得由被测计算器生成。 */
    fun expectedContent(): SeasonStatsData = SeasonStatsData(
        year = SEASON_YEAR,
        month = SEASON_MONTH,
        hero = SeasonHeroStats(
            recordedRounds = 4,
            totalStars = 17,
            maxStarsSum = 24,
            starCompletion = 17.0 / 24.0,
            fullRoundCount = 1,
            fullRoundRate = 0.25,
        ),
        rounds = listOf(
            roundStats(round = 1, memberCount = 2, attacked = 2, stars = 5, max = 6, full = false),
            roundStats(round = 2, memberCount = 2, attacked = 1, stars = 3, max = 6, full = false),
            roundStats(round = 3, memberCount = 3, attacked = 2, stars = 6, max = 9, full = false),
            roundStats(round = 4, memberCount = 1, attacked = 1, stars = 3, max = 3, full = true),
        ),
        members = listOf(
            SeasonMemberStats(
                memberId = 1L,
                displayName = NAME_ALPHA,
                inRoster = true,
                appearedRounds = 4,
                attackedRounds = 4,
                absentRounds = 0,
                totalStars = 12,
                threeStarCount = 4,
            ),
            SeasonMemberStats(
                memberId = 2L,
                displayName = NAME_BETA,
                inRoster = true,
                appearedRounds = 2,
                attackedRounds = 2,
                absentRounds = 2,
                totalStars = 5,
                threeStarCount = 1,
            ),
            SeasonMemberStats(
                memberId = 3L,
                displayName = NAME_GAMMA,
                inRoster = false,
                appearedRounds = 2,
                attackedRounds = 0,
                absentRounds = 2,
                totalStars = 0,
                threeStarCount = 0,
            ),
        ),
    )

    private fun roundStats(
        round: Int,
        memberCount: Int,
        attacked: Int,
        stars: Int,
        max: Int,
        full: Boolean,
    ): SeasonRoundStats = SeasonRoundStats(
        eventId = "league-$round",
        eventName = WarNaming.format(SEASON_YEAR, SEASON_MONTH, round, WarType.LEAGUE),
        round = round,
        createdAt = createdAt(round),
        memberCount = memberCount,
        attackedMemberCount = attacked,
        totalStars = stars,
        maxStars = max,
        isFull = full,
    )
}

internal fun member(id: Long, name: String): Member = Member(
    id = id,
    key = "key-$id",
    canonicalName = name,
    createdAt = 1_000L + id,
)

internal fun rosterMember(member: Member, role: Role): RosterMember = RosterMember(
    member = member,
    entry = RosterEntry(
        memberId = member.id,
        role = role,
        joinedAt = 2_000L + member.id,
        sortOrder = member.id.toInt() * 1024,
    ),
)

/** 注入真实的 [ObserveSeasonStatsUseCase] + fake repositories（优先真 use case 的口径）。 */
internal class SeasonTestEnvironment(
    details: List<WarEventDetail> = SeasonFixture.details,
    members: List<Member> = SeasonFixture.members,
    roster: List<RosterMember> = SeasonFixture.roster,
) {
    val warEventRepository = FakeSeasonWarEventRepository(details)
    val memberRepository = FakeSeasonMemberRepository(members)
    val rosterRepository = FakeSeasonRosterRepository(roster)
    val viewModel = SeasonViewModel(
        ObserveSeasonStatsUseCase(
            warEventRepository = warEventRepository,
            memberRepository = memberRepository,
            rosterRepository = rosterRepository,
        ),
    )
}

internal class FakeSeasonWarEventRepository(initialDetails: List<WarEventDetail>) : WarEventRepository {

    val detailsFlow = MutableStateFlow(initialDetails)
    val observedRequests = mutableListOf<Triple<WarType, Int, Int>>()

    /** 置 true 后，下一次订阅立即失败，用于验证 Failure + retry。 */
    var failNextSubscription = false

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> {
        observedRequests += Triple(type, year, month)
        return flow {
            if (failNextSubscription) {
                failNextSubscription = false
                throw IllegalStateException("season read failed")
            }
            emitAll(detailsFlow)
        }
    }

    override fun observeEvents(): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventCount(): Flow<Int> = flowOf(0)

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> = flowOf(null)

    override suspend fun getByExternalKey(externalKey: String): WarEvent? = null

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        error("赛季测试不写库")
    }

    override suspend fun deleteEvent(eventId: String) {
        error("赛季测试不写库")
    }

    override fun observeEventsByTypeAndMonth(type: WarType, year: Int, month: Int): Flow<List<WarEvent>> =
        flowOf(emptyList())

    override suspend fun getEventDetail(eventId: String): WarEventDetail? = null

    override suspend fun renameEvent(eventId: String, newName: String) {
        error("赛季测试不写库")
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        error("赛季测试不写库")
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        error("赛季测试不写库")
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        error("赛季测试不写库")
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        error("赛季测试不写库")
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        error("赛季测试不写库")
    }
}

internal class FakeSeasonMemberRepository(private val initialMembers: List<Member>) : MemberRepository {

    private val membersFlow = MutableStateFlow(initialMembers)

    override fun observeMembers(): Flow<List<Member>> = membersFlow

    override fun observeMemberCount(): Flow<Int> = flowOf(initialMembers.size)

    override suspend fun getById(memberId: Long): Member? = initialMembers.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? = null

    override suspend fun findByCanonicalName(canonicalName: String): Member? = null

    override suspend fun getIdentityCandidates(): List<com.cocwar.next.domain.imports.MemberCandidateProfile> =
        emptyList()

    override suspend fun insertMember(member: Member): Member = error("赛季测试不写库")

    override suspend fun deleteMember(memberId: Long) {
        error("赛季测试不写库")
    }
}

internal class FakeSeasonRosterRepository(private val initialRoster: List<RosterMember>) : RosterRepository {

    private val rosterFlow = MutableStateFlow(initialRoster)

    override fun observeRoster(): Flow<List<RosterMember>> = rosterFlow

    override fun observeRosterCount(): Flow<Int> = flowOf(initialRoster.size)

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        initialRoster.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        error("赛季测试不写库")
    }

    override suspend fun deleteEntry(memberId: Long) {
        error("赛季测试不写库")
    }

    override suspend fun allocateNextSortOrder(): Int = error("赛季测试不分配排序")
}
