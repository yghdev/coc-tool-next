package com.cocwar.next.domain.usecase.stats

import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.rule.scope.MonthWindow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * 统计 use case 单测用的 Repository 测试替身。
 *
 * 只实现读路径；写路径在统计用例里不会被调用，显式抛 [UnsupportedOperationException]
 * 以在误用时立即暴露。
 */
internal class FakeStatsWarEventRepository(
    private val allEvents: List<WarEvent> = emptyList(),
    detailsByTypeAndMonth: Map<Pair<WarType, Int>, List<WarEventDetail>> = emptyMap(),
) : WarEventRepository {

    private val eventsFlow = MutableStateFlow(allEvents)
    private val detailsFlows = mutableMapOf<Pair<WarType, Int>, MutableStateFlow<List<WarEventDetail>>>()

    init {
        detailsByTypeAndMonth.forEach { (key, details) ->
            detailsFlows[key] = MutableStateFlow(details)
        }
    }

    fun detailsFlow(type: WarType, month: Int): MutableStateFlow<List<WarEventDetail>> =
        detailsFlows.getOrPut(type to month) { MutableStateFlow(emptyList()) }

    fun setDetails(type: WarType, month: Int, details: List<WarEventDetail>) {
        detailsFlow(type, month).value = details
    }

    override fun observeEvents(): Flow<List<WarEvent>> = eventsFlow

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> =
        eventsFlow.map { events ->
            events.filter { event ->
                val eventMonth = MonthWindow.yearMonthOf(event.createdAt)
                eventMonth.year == year && eventMonth.month == month
            }
        }

    override fun observeEventCount(): Flow<Int> = eventsFlow.map { it.size }

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> =
        MutableStateFlow(allDetails().firstOrNull { it.event.id == eventId })

    override fun observeEventsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEvent>> = eventsFlow.map { events ->
        events.filter { event ->
            val eventMonth = MonthWindow.yearMonthOf(event.createdAt)
            event.type == type && eventMonth.year == year && eventMonth.month == month
        }
    }

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> = detailsFlow(type, month)

    override suspend fun getByExternalKey(externalKey: String): WarEvent? =
        allEvents.firstOrNull { it.externalKey == externalKey }

    override suspend fun getEventDetail(eventId: String): WarEventDetail? =
        allDetails().firstOrNull { it.event.id == eventId }

    private fun allDetails(): List<WarEventDetail> = detailsFlows.values.flatMap { it.value }

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun deleteEvent(eventId: String) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun renameEvent(eventId: String, newName: String) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: com.cocwar.next.domain.model.LinkStatus,
    ) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }
}

internal class FakeStatsMemberRepository(
    private val members: List<Member> = emptyList(),
) : MemberRepository {

    private val membersFlow = MutableStateFlow(members)

    override fun observeMembers(): Flow<List<Member>> = membersFlow

    override fun observeMemberCount(): Flow<Int> = membersFlow.map { it.size }

    override suspend fun getById(memberId: Long): Member? = members.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? = members.firstOrNull { it.key == key }

    override suspend fun findByCanonicalName(canonicalName: String): Member? =
        members.firstOrNull { it.canonicalName == canonicalName }

    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> = emptyList()

    override suspend fun insertMember(member: Member): Member {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun deleteMember(memberId: Long) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }
}

internal class FakeStatsRosterRepository(
    private val roster: List<RosterMember> = emptyList(),
) : RosterRepository {

    private val rosterFlow = MutableStateFlow(roster)

    override fun observeRoster(): Flow<List<RosterMember>> = rosterFlow

    override fun observeRosterCount(): Flow<Int> = rosterFlow.map { it.size }

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        roster.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun deleteEntry(memberId: Long) {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }

    override suspend fun allocateNextSortOrder(): Int {
        throw UnsupportedOperationException("统计用例测试不覆盖写入路径")
    }
}
