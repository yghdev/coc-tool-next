package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitResult
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.repository.WarImportRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * 导入页 ViewModel 测试用的假仓库：只实现被调用到的方法，其余一律 `error`。
 *
 * 解析器 / 匹配器 / 消歧用的是**真实现**（domain 层纯函数），保证测试覆盖的是真实链路。
 */
internal fun candidateProfile(
    memberId: Long,
    canonicalName: String,
    inRoster: Boolean = true,
    sortOrder: Int? = if (inRoster) memberId.toInt() * 1024 else null,
    role: Role? = if (inRoster) Role.MEMBER else null,
): MemberCandidateProfile = MemberCandidateProfile(
    memberId = memberId,
    canonicalName = canonicalName,
    inRoster = inRoster,
    sortOrder = sortOrder,
    role = role,
)

internal class FakeMemberRepository(
    var candidates: List<MemberCandidateProfile> = emptyList(),
) : MemberRepository {

    override fun observeMembers(): Flow<List<Member>> = flowOf(emptyList())

    override fun observeMemberCount(): Flow<Int> = flowOf(candidates.size)

    override suspend fun getById(memberId: Long): Member? = null

    override suspend fun getByKey(key: String): Member? = null

    override suspend fun findByCanonicalName(canonicalName: String): Member? = null

    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> = candidates

    override suspend fun insertMember(member: Member): Member = error("导入页测试不直接写身份")

    override suspend fun deleteMember(memberId: Long) = error("导入页测试不删身份")
}

internal class FakeRosterRepository(
    var roster: List<RosterMember> = emptyList(),
) : RosterRepository {

    override fun observeRoster(): Flow<List<RosterMember>> = flowOf(roster)

    override fun observeRosterCount(): Flow<Int> = flowOf(roster.size)

    override suspend fun getEntry(memberId: Long): RosterEntry? = null

    override suspend fun upsertEntry(entry: RosterEntry) = error("导入页测试不写花名册")

    override suspend fun deleteEntry(memberId: Long) = error("导入页测试不删花名册")

    override suspend fun allocateNextSortOrder(): Int = 1024
}

internal class FakeWarEventRepository(
    var eventsInMonth: List<WarEvent> = emptyList(),
    var eventSignatures: List<EventSignature> = emptyList(),
) : WarEventRepository {

    override fun observeEvents(): Flow<List<WarEvent>> = flowOf(eventsInMonth)

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> = flowOf(eventsInMonth)

    override fun observeEventCount(): Flow<Int> = flowOf(eventsInMonth.size)

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> = flowOf(null)

    override suspend fun getByExternalKey(externalKey: String): WarEvent? = null

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) =
        error("导入页走 WarImportRepository，不走 saveWarEvent")

    override suspend fun deleteEvent(eventId: String) = error("导入页测试不删战报")

    override fun observeEventsByTypeAndMonth(type: WarType, year: Int, month: Int): Flow<List<WarEvent>> =
        flowOf(eventsInMonth.filter { it.type == type })

    // 导入页完全不使用统计聚合；返回空 Flow 保持 fake 最小。
    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> = flowOf(emptyList())

    override suspend fun getEventDetail(eventId: String): WarEventDetail? = null

    override suspend fun findEventSignaturesOnDay(
        type: WarType,
        epochMillis: Long,
    ): List<EventSignature> = eventSignatures.filter { it.type == type }

    override suspend fun renameEvent(eventId: String, newName: String) = error("导入页测试不改名")

    override suspend fun updateEventDate(eventId: String, createdAt: Long) = error("导入页测试不改日期")

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) =
        error("导入页测试不改进攻")

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) =
        error("导入页测试不改本场名")

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) = error("导入页测试不改身份")

    override suspend fun restoreEvent(detail: WarEventDetail) = error("导入页测试不还原")
}

internal class FakeWarImportRepository(
    var leagueCount: Int = 0,
    var failure: Exception? = null,
) : WarImportRepository {

    var commitCalls: Int = 0
    val requests: MutableList<ImportCommitRequest> = mutableListOf()

    val lastRequest: ImportCommitRequest
        get() = requests.last()

    override suspend fun commitImport(request: ImportCommitRequest): ImportCommitResult {
        commitCalls++
        requests += request
        failure?.let { throw it }
        return ImportCommitResult(
            eventId = "event-1",
            eventName = "2026110001",
            newMemberCount = request.rows.size,
        )
    }

    override suspend fun countLeagueEventsInMonth(createdAt: Long): Int = leagueCount
}

internal fun rosterMember(
    memberId: Long,
    name: String,
    role: Role = Role.MEMBER,
    sortOrder: Int = memberId.toInt() * 1024,
): RosterMember = RosterMember(
    member = Member(
        id = memberId,
        key = "key-$memberId",
        canonicalName = name,
        createdAt = 1_700_000_000_000L,
    ),
    entry = RosterEntry(
        memberId = memberId,
        role = role,
        joinedAt = 1_700_000_000_000L,
        sortOrder = sortOrder,
    ),
)
