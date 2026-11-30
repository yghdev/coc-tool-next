package com.cocwar.next.feature.eventdetail

import com.cocwar.next.domain.export.CsvExportAttack
import com.cocwar.next.domain.export.CsvExportEvent
import com.cocwar.next.domain.export.CsvExportMember
import com.cocwar.next.domain.export.CsvExportRepository
import com.cocwar.next.domain.imports.MemberCandidateProfile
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
import com.cocwar.next.domain.rule.scope.MonthWindow
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal const val EVENT_ID = "event-1"

/** 固定业务时间：2026-11-04 18:30（东八区），避免测试依赖运行机时区/当前时间。 */
internal val FIXED_CREATED_AT: Long = LocalDate.of(2026, 11, 4)
    .atTime(18, 30)
    .atOffset(MonthWindow.OFFSET)
    .toInstant()
    .toEpochMilli()

internal fun member(id: Long, name: String): Member = Member(
    id = id,
    key = "key-$id",
    canonicalName = name,
    createdAt = 1_000L + id,
)

internal fun rosterMember(id: Long, name: String, role: Role): RosterMember = RosterMember(
    member = member(id, name),
    entry = RosterEntry(
        memberId = id,
        role = role,
        joinedAt = 2_000L + id,
        sortOrder = id.toInt() * 1024,
    ),
)

internal fun warMember(
    id: Long,
    memberId: Long,
    playerName: String,
    rank: Int,
    totalStars: Int,
    roleSnapshot: Role = Role.MEMBER,
    linkStatus: LinkStatus = LinkStatus.CONFIRMED,
    rawName: String = playerName,
): WarMember = WarMember(
    id = id,
    eventId = EVENT_ID,
    memberId = memberId,
    rawName = rawName,
    playerName = playerName,
    rank = rank,
    roleSnapshot = roleSnapshot,
    totalStars = totalStars,
    linkStatus = linkStatus,
)

internal fun attack(
    id: Long,
    warMemberId: Long,
    order: Int,
    destruction: Int,
    opponentRank: Int? = null,
    rawStars: Int? = null,
): Attack = Attack(
    id = id,
    warMemberId = warMemberId,
    order = order,
    destruction = destruction,
    opponentRank = opponentRank,
    rawStars = rawStars,
)

internal fun warEvent(
    type: WarType = WarType.WAR,
    round: Int = 0,
    name: String = "0261101",
    clanTotalStars: Int = 5,
): WarEvent = WarEvent(
    id = EVENT_ID,
    externalKey = EVENT_ID,
    name = name,
    type = type,
    round = round,
    clanTotalStars = clanTotalStars,
    clanTotalDestruction = "83.3%",
    createdAt = FIXED_CREATED_AT,
    importedAt = FIXED_CREATED_AT + 60_000L,
)

/**
 * 标准 fixture：
 * - rank1「余味」有效贡献 3 星，1 刀 100%（对位 1），第 2 槽空刀；快照首领，在册长老 → 展示长老；
 * - rank2「余味2」2 星、待确认（不在册，回退快照成员），1 刀 50%（对手 4 → 下位）；
 * - rank3「阿丙」0 星，两槽都空刀；在册成员；
 * - 另有身份 40「丁」未在本场，用于身份纠正候选。
 */
internal fun sampleDetail(): WarEventDetail = WarEventDetail(
    event = warEvent(),
    members = listOf(
        WarMemberWithAttacks(
            warMember = warMember(
                id = 101,
                memberId = 10,
                playerName = "余味",
                rank = 1,
                totalStars = 3,
                roleSnapshot = Role.LEADER,
            ),
            attacks = listOf(
                attack(id = 1001, warMemberId = 101, order = 1, destruction = 100, opponentRank = 1),
                attack(id = 1002, warMemberId = 101, order = 2, destruction = 0),
            ),
        ),
        WarMemberWithAttacks(
            warMember = warMember(
                id = 102,
                memberId = 20,
                playerName = "余味2",
                rank = 2,
                totalStars = 2,
                linkStatus = LinkStatus.PENDING,
            ),
            attacks = listOf(
                attack(id = 1003, warMemberId = 102, order = 1, destruction = 50, opponentRank = 4),
            ),
        ),
        WarMemberWithAttacks(
            warMember = warMember(id = 103, memberId = 30, playerName = "阿丙", rank = 3, totalStars = 0),
            attacks = listOf(
                attack(id = 1004, warMemberId = 103, order = 1, destruction = 0),
                attack(id = 1005, warMemberId = 103, order = 2, destruction = 0),
            ),
        ),
    ),
)

internal fun sampleRoster(): List<RosterMember> = listOf(
    rosterMember(id = 10, name = "余味", role = Role.ELDER),
    rosterMember(id = 30, name = "阿丙", role = Role.MEMBER),
)

internal fun sampleMembers(): List<Member> = listOf(
    member(id = 10, name = "余味"),
    member(id = 20, name = "余味2"),
    member(id = 30, name = "阿丙"),
    member(id = 40, name = "丁"),
)

/** 单人 fixture：用于验证关系箭头、空刀集合等单点口径。 */
internal fun singleMemberDetail(
    rank: Int = 1,
    destruction: Int = 50,
    opponentRank: Int? = 1,
): WarEventDetail = WarEventDetail(
    event = warEvent(clanTotalStars = 2),
    members = listOf(
        WarMemberWithAttacks(
            warMember = warMember(id = 201, memberId = 10, playerName = "余味", rank = rank, totalStars = 2),
            attacks = listOf(
                attack(id = 2001, warMemberId = 201, order = 1, destruction = destruction, opponentRank = opponentRank),
                attack(id = 2002, warMemberId = 201, order = 2, destruction = 0),
            ),
        ),
    ),
)

internal class TestEnvironment(
    detail: WarEventDetail? = sampleDetail(),
    roster: List<RosterMember> = sampleRoster(),
    members: List<Member> = sampleMembers(),
    csvEvents: Map<String, CsvExportEvent> = mapOf(EVENT_ID to csvExportEvent()),
    // 测试环境把「重计算调度器」接到 Dispatchers.Main：runTest 类已 setMain 成测试调度器，
    // upstream 与收集同队列，避免 Default 真实线程在 resetMain 后触碰 Main 的未捕获异常。
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
) {
    val warEventRepository = FakeWarEventRepository(detail)
    val memberRepository = FakeMemberRepository(members)
    val rosterRepository = FakeRosterRepository(roster)
    val csvExportRepository = FakeCsvExportRepository(csvEvents)
    val viewModel = EventDetailViewModel(
        warEventRepository = warEventRepository,
        memberRepository = memberRepository,
        rosterRepository = rosterRepository,
        csvExportRepository = csvExportRepository,
        traceRepository = FakeEventTraceRepository(),
        defaultDispatcher = dispatcher,
    )
}

/** 单场 CSV 导出 fixture：与 FR-8.4 的 11 列契约一致的最小数据。 */
internal fun csvExportEvent(
    id: String = EVENT_ID,
    name: String = "0261101",
    type: WarType = WarType.WAR,
    createdAt: Long = FIXED_CREATED_AT,
    members: List<CsvExportMember> = listOf(
        CsvExportMember(
            rank = 1,
            name = "余味",
            role = Role.LEADER,
            totalStars = 3,
            attacks = listOf(CsvExportAttack(destruction = 100, opponentRank = 1)),
        ),
    ),
): CsvExportEvent = CsvExportEvent(
    id = id,
    name = name,
    type = type,
    createdAt = createdAt,
    members = members,
)

internal class FakeCsvExportRepository(
    private val events: Map<String, CsvExportEvent> = mapOf(EVENT_ID to csvExportEvent()),
) : CsvExportRepository {

    val loadEventCalls = mutableListOf<String>()
    var loadError: Exception? = null

    /** 非空时 loadEvent 挂起等待，用于验证导出防重入。 */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun loadAllEvents(): List<CsvExportEvent> = events.values.toList()

    override suspend fun loadEvent(eventId: String): CsvExportEvent? {
        loadEventCalls += eventId
        gate?.await()
        loadError?.let { throw it }
        return events[eventId]
    }
}

internal class FakeWarEventRepository(initialDetail: WarEventDetail?) : WarEventRepository {

    val detailFlow = MutableStateFlow(initialDetail)
    val renameEventCalls = mutableListOf<Pair<String, String>>()
    val updateEventDateCalls = mutableListOf<Pair<String, Long>>()
    val updateAttackCalls = mutableListOf<UpdateAttackCall>()
    val renameWarMemberCalls = mutableListOf<Pair<Long, String>>()
    val identityCalls = mutableListOf<IdentityCall>()

    var renameWarMemberError: Exception? = null
    var identityError: Exception? = null
    var operationError: Exception? = null

    override fun observeEvents(): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> = flowOf(emptyList())

    override fun observeEventCount(): Flow<Int> = flowOf(0)

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> = detailFlow

    override suspend fun getByExternalKey(externalKey: String): WarEvent? = null

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        error("详情测试不写库")
    }

    override suspend fun deleteEvent(eventId: String) {
        error("详情测试不写库")
    }

    override fun observeEventsByTypeAndMonth(type: WarType, year: Int, month: Int): Flow<List<WarEvent>> =
        flowOf(emptyList())

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> = flowOf(emptyList())

    override suspend fun getEventDetail(eventId: String): WarEventDetail? = detailFlow.value

    override suspend fun renameEvent(eventId: String, newName: String) {
        operationError?.let { throw it }
        renameEventCalls += eventId to newName
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        operationError?.let { throw it }
        updateEventDateCalls += eventId to createdAt
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        operationError?.let { throw it }
        updateAttackCalls += UpdateAttackCall(attackId, destruction, opponentRank)
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        renameWarMemberError?.let { throw it }
        renameWarMemberCalls += warMemberId to newPlayerName
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        identityError?.let { throw it }
        identityCalls += IdentityCall(warMemberId, targetMemberId, linkStatus)
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        error("详情测试不写库")
    }
}

internal data class UpdateAttackCall(
    val attackId: Long,
    val destruction: Int,
    val opponentRank: Int?,
)

internal data class IdentityCall(
    val warMemberId: Long,
    val targetMemberId: Long,
    val linkStatus: LinkStatus,
)

internal class FakeMemberRepository(private val initialMembers: List<Member>) : MemberRepository {

    val membersFlow = MutableStateFlow(initialMembers)

    override fun observeMembers(): Flow<List<Member>> = membersFlow

    override fun observeMemberCount(): Flow<Int> = flowOf(initialMembers.size)

    override suspend fun getById(memberId: Long): Member? = initialMembers.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? = null

    override suspend fun findByCanonicalName(canonicalName: String): Member? = null

    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> = emptyList()

    override suspend fun insertMember(member: Member): Member = error("详情测试不写库")

    override suspend fun deleteMember(memberId: Long) {
        error("详情测试不写库")
    }
}

internal class FakeRosterRepository(private val initialRoster: List<RosterMember>) : RosterRepository {

    val rosterFlow = MutableStateFlow(initialRoster)

    override fun observeRoster(): Flow<List<RosterMember>> = rosterFlow

    override fun observeRosterCount(): Flow<Int> = flowOf(initialRoster.size)

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        initialRoster.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        error("详情测试不写库")
    }

    override suspend fun deleteEntry(memberId: Long) {
        error("详情测试不写库")
    }

    override suspend fun allocateNextSortOrder(): Int = error("详情测试不分配排序")
}
