package com.cocwar.next.feature.stats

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
import com.cocwar.next.domain.usecase.stats.ObserveMonthlyStatsUseCase
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * 统计页测试 fixture：固定时钟 + 可控 fake Repository + 真实 use case 的构造器 + 手写 UI 测试数据。
 *
 * 期望值只来自 PRD FR-4 / 6.x 口径与固定数据，不来自被测 UI 自身。
 */

internal val STATS_FIXED_NOW: Long = utc8Millis(2026, 11, 4)

/** 东八区时间戳（PRD 6.10）。 */
internal fun utc8Millis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 12,
    minute: Int = 0,
): Long = LocalDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour, minute))
    .atOffset(ZoneOffset.ofHours(8))
    .toInstant()
    .toEpochMilli()

internal fun statsMember(id: Long, name: String): Member = Member(
    id = id,
    key = "member-key-$id",
    canonicalName = name,
    createdAt = utc8Millis(2026, 1, 1),
)

internal fun statsRosterMember(
    member: Member,
    role: Role = Role.MEMBER,
    sortOrder: Int = (member.id * 1024).toInt(),
): RosterMember = RosterMember(
    member = member,
    entry = RosterEntry(memberId = member.id, role = role, sortOrder = sortOrder),
)

internal fun statsAttack(
    warMemberId: Long,
    order: Int,
    destruction: Int,
    opponentRank: Int? = null,
    rawStars: Int? = null,
): Attack = Attack(
    warMemberId = warMemberId,
    order = order,
    destruction = destruction,
    opponentRank = opponentRank,
    rawStars = rawStars,
)

internal fun statsWarEvent(
    id: String,
    createdAt: Long,
    type: WarType = WarType.WAR,
    round: Int = 0,
    name: String = if (type == WarType.WAR) "0261101" else "126110${round}",
    totalStars: Int = 30,
): WarEvent = WarEvent(
    id = id,
    externalKey = id,
    name = name,
    type = type,
    round = round,
    clanTotalStars = totalStars,
    clanTotalDestruction = "82.0%",
    createdAt = createdAt,
    importedAt = createdAt,
)

internal fun statsWarMember(
    eventId: String,
    memberId: Long,
    rank: Int,
    totalStars: Int,
    attacks: List<Attack> = emptyList(),
    linkStatus: LinkStatus = LinkStatus.CONFIRMED,
): WarMemberWithAttacks = WarMemberWithAttacks(
    warMember = WarMember(
        id = memberId,
        eventId = eventId,
        memberId = memberId,
        rawName = "成员$memberId",
        playerName = "成员$memberId",
        rank = rank,
        roleSnapshot = Role.MEMBER,
        totalStars = totalStars,
        linkStatus = linkStatus,
    ),
    attacks = attacks,
)

internal fun statsDetail(event: WarEvent, members: List<WarMemberWithAttacks>): WarEventDetail =
    WarEventDetail(event = event, members = members)

/**
 * 统计页 fake 战报仓库：use case 只需要三条读流，其余写方法测试中不会调用。
 */
internal class FakeStatsWarEventRepository : WarEventRepository {

    val details = MutableStateFlow<List<WarEventDetail>>(emptyList())
    val monthEvents = MutableStateFlow<List<WarEvent>>(emptyList())
    val globalCount = MutableStateFlow(0)
    val detailQueries = mutableListOf<Triple<WarType, Int, Int>>()
    var failDetails = false

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> {
        detailQueries += Triple(type, year, month)
        return if (failDetails) {
            flow { throw IllegalStateException("统计读取失败") }
        } else {
            details.map { list -> list.filter { it.event.type == type }.sortedBy { it.event.createdAt } }
        }
    }

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> = monthEvents

    override fun observeEventCount(): Flow<Int> = globalCount

    override fun observeEvents(): Flow<List<WarEvent>> = monthEvents

    override fun observeEventsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEvent>> = monthEvents.map { list -> list.filter { it.type == type } }

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> =
        details.map { list -> list.firstOrNull { it.event.id == eventId } }

    override suspend fun getByExternalKey(externalKey: String): WarEvent? = null

    override suspend fun getEventDetail(eventId: String): WarEventDetail? =
        details.value.firstOrNull { it.event.id == eventId }

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        error("统计测试不写库")
    }

    override suspend fun deleteEvent(eventId: String) {
        error("统计测试不写库")
    }

    override suspend fun renameEvent(eventId: String, newName: String) {
        error("统计测试不写库")
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        error("统计测试不写库")
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        error("统计测试不写库")
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        error("统计测试不写库")
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        error("统计测试不写库")
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        error("统计测试不写库")
    }
}

internal class FakeStatsMemberRepository : MemberRepository {

    val members = MutableStateFlow<List<Member>>(emptyList())

    override fun observeMembers(): Flow<List<Member>> = members

    override fun observeMemberCount(): Flow<Int> = members.map { it.size }

    override suspend fun getById(memberId: Long): Member? = members.value.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? = members.value.firstOrNull { it.key == key }

    override suspend fun findByCanonicalName(canonicalName: String): Member? =
        members.value.firstOrNull { it.canonicalName == canonicalName }

    override suspend fun getIdentityCandidates(): List<com.cocwar.next.domain.imports.MemberCandidateProfile> =
        emptyList()

    override suspend fun insertMember(member: Member): Member = error("统计测试不写库")

    override suspend fun deleteMember(memberId: Long) {
        error("统计测试不写库")
    }
}

internal class FakeStatsRosterRepository : RosterRepository {

    val roster = MutableStateFlow<List<RosterMember>>(emptyList())

    override fun observeRoster(): Flow<List<RosterMember>> = roster

    override fun observeRosterCount(): Flow<Int> = roster.map { it.size }

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        roster.value.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        error("统计测试不写库")
    }

    override suspend fun deleteEntry(memberId: Long) {
        error("统计测试不写库")
    }

    override suspend fun allocateNextSortOrder(): Int = error("统计测试不写库")
}

internal fun createStatsUseCase(
    warEventRepository: FakeStatsWarEventRepository,
    memberRepository: FakeStatsMemberRepository,
    rosterRepository: FakeStatsRosterRepository,
    defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
): ObserveMonthlyStatsUseCase = ObserveMonthlyStatsUseCase(
    warEventRepository = warEventRepository,
    memberRepository = memberRepository,
    rosterRepository = rosterRepository,
    defaultDispatcher = defaultDispatcher,
)
