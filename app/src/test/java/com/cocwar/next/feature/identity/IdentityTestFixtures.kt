package com.cocwar.next.feature.identity

import com.cocwar.next.domain.backup.AutoBackupFailedException
import com.cocwar.next.domain.backup.AutoBackupInfo
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupExportResult
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.IdentityOperationType
import com.cocwar.next.domain.identity.KeepRoster
import com.cocwar.next.domain.identity.MemberEventHistory
import com.cocwar.next.domain.identity.MemberOperationImpact
import com.cocwar.next.domain.identity.MergeImpact
import com.cocwar.next.domain.identity.MergeResult
import com.cocwar.next.domain.identity.MergeSuggestion
import com.cocwar.next.domain.identity.MergeSuggestionPlanner
import com.cocwar.next.domain.identity.PendingCorrectionResult
import com.cocwar.next.domain.identity.PendingIdentityRecord
import com.cocwar.next.domain.identity.RenameResult
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.repository.IdentityCommandRepository
import com.cocwar.next.domain.repository.IdentityRepository
import com.cocwar.next.domain.repository.MemberNameOccupiedException
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** 固定业务时间，避免测试依赖当前时钟。 */
internal const val IDENTITY_NOW: Long = 1_760_000_000_000L

internal object IdentityFixture {

    val alice = member(id = 1L, name = "Alice")
    val bob = member(id = 2L, name = "Bob")
    val gamma = member(id = 3L, name = "Gamma")
    val clashKing = member(id = 5L, name = "ClashKing")
    val clashKing1 = member(id = 6L, name = "ClashKing1")

    /** Alice/Bob 在册；Gamma 已离队；ClashKing 两兄弟用于合并建议且都未在册。 */
    val members: List<Member> = listOf(alice, bob, gamma, clashKing, clashKing1)

    val roster: List<RosterMember> = listOf(
        rosterMember(alice, Role.LEADER),
        rosterMember(bob, Role.MEMBER),
    )

    val pending: List<PendingIdentityRecord> = listOf(
        PendingIdentityRecord(
            warMemberId = 101L,
            eventId = "event-1",
            eventName = "0261101",
            eventCreatedAt = IDENTITY_NOW,
            rank = 1,
            playerName = "余味",
            memberId = alice.id,
            memberName = alice.canonicalName,
        ),
        PendingIdentityRecord(
            warMemberId = 102L,
            eventId = "event-2",
            eventName = "0261102",
            eventCreatedAt = IDENTITY_NOW + 1_000L,
            rank = 2,
            playerName = "余味1",
            memberId = bob.id,
            memberName = bob.canonicalName,
        ),
    )

    val operations: List<IdentityOperation> = listOf(
        IdentityOperation(
            id = 1L,
            type = IdentityOperationType.RENAME,
            sourceMemberId = alice.id,
            sourceName = "AliceOld",
            targetMemberId = alice.id,
            targetName = alice.canonicalName,
            affectedWarRecords = 3,
            createdAt = IDENTITY_NOW,
        ),
        IdentityOperation(
            id = 2L,
            type = IdentityOperationType.MERGE,
            sourceMemberId = bob.id,
            sourceName = bob.canonicalName,
            targetMemberId = alice.id,
            targetName = alice.canonicalName,
            affectedWarRecords = 4,
            createdAt = IDENTITY_NOW + 1_000L,
        ),
    )

    /** ClashKing / ClashKing1 名字相似度 0.9 且从未同场 → 规划器应给出 1 条建议。 */
    val histories: List<MemberEventHistory> = listOf(
        MemberEventHistory(alice, setOf("event-1")),
        MemberEventHistory(bob, setOf("event-2")),
        MemberEventHistory(gamma, setOf("event-3")),
        MemberEventHistory(clashKing, setOf("event-4")),
        MemberEventHistory(clashKing1, setOf("event-5")),
    )

    val suggestions: List<MergeSuggestion> =
        MergeSuggestionPlanner.suggest(histories)

    val aliceRenameImpact = MemberOperationImpact(
        member = alice,
        inRoster = true,
        warRecordCount = 5,
        pendingRecordCount = 2,
    )

    /** Alice / Bob 都在册：必须由用户选择保留哪条在册记录。 */
    val mergeAliceBob = MergeImpact(
        source = bob,
        target = alice,
        sourceWarRecordCount = 2,
        targetWarRecordCount = 3,
        sourceInRoster = true,
        targetInRoster = true,
    )

    val mergeGammaBob = MergeImpact(
        source = gamma,
        target = bob,
        sourceWarRecordCount = 1,
        targetWarRecordCount = 2,
        sourceInRoster = false,
        targetInRoster = true,
    )

    /** 同场冲突：合并必须被拒绝（数据一字不动）。 */
    val mergeCoOccurred = MergeImpact(
        source = gamma,
        target = bob,
        sourceWarRecordCount = 1,
        targetWarRecordCount = 2,
        sourceInRoster = false,
        targetInRoster = true,
        coOccurringEventNames = listOf("0261101", "0261102"),
    )

    val mergeSuggestionPair = MergeImpact(
        source = clashKing1,
        target = clashKing,
        sourceWarRecordCount = 1,
        targetWarRecordCount = 1,
        sourceInRoster = false,
        targetInRoster = false,
    )
}

internal class IdentityCallLog {
    val entries = mutableListOf<String>()

    fun add(entry: String) {
        entries += entry
    }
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

/**
 * 身份页测试环境：真实 ViewModel + fake repositories。
 *
 * 不碰数据库/真实时钟；写操作顺序记录在共享 [log] 里，用于验证「自动备份先于写库」。
 */
internal class IdentityTestEnvironment(
    pending: List<PendingIdentityRecord> = IdentityFixture.pending,
    operations: List<IdentityOperation> = IdentityFixture.operations,
    members: List<Member> = IdentityFixture.members,
    roster: List<RosterMember> = IdentityFixture.roster,
    histories: List<MemberEventHistory> = IdentityFixture.histories,
    mergeImpacts: Map<Pair<Long, Long>, MergeImpact> = mapOf(
        (IdentityFixture.bob.id to IdentityFixture.alice.id) to IdentityFixture.mergeAliceBob,
        (IdentityFixture.alice.id to IdentityFixture.bob.id) to IdentityFixture.mergeAliceBob,
        (IdentityFixture.gamma.id to IdentityFixture.bob.id) to IdentityFixture.mergeGammaBob,
        (IdentityFixture.clashKing1.id to IdentityFixture.clashKing.id) to IdentityFixture.mergeSuggestionPair,
    ),
) {
    val log = IdentityCallLog()
    val identityRepository = FakeIdentityRepository(
        pending = pending,
        operations = operations,
        histories = histories,
        renameImpacts = mapOf(IdentityFixture.alice.id to IdentityFixture.aliceRenameImpact),
        mergeImpacts = mergeImpacts,
    )
    val commandRepository = FakeIdentityCommandRepository(log = log)
    val memberRepository = FakeIdentityMemberRepository(members)
    val rosterRepository = FakeIdentityRosterRepository(roster)
    val backupRepository = FakeIdentityBackupRepository(log = log)
    val viewModel = IdentityViewModel(
        identityRepository = identityRepository,
        identityCommandRepository = commandRepository,
        memberRepository = memberRepository,
        rosterRepository = rosterRepository,
        backupRepository = backupRepository,
    )
}

internal class FakeIdentityRepository(
    pending: List<PendingIdentityRecord>,
    operations: List<IdentityOperation>,
    var histories: List<MemberEventHistory>,
    private val renameImpacts: Map<Long, MemberOperationImpact>,
    private val mergeImpacts: Map<Pair<Long, Long>, MergeImpact>,
) : IdentityRepository {

    val pendingFlow = MutableStateFlow(pending)
    val operationsFlow = MutableStateFlow(operations)

    var historiesError: Exception? = null

    override fun observePendingIdentities(): Flow<List<PendingIdentityRecord>> = pendingFlow

    override fun observeOperations(): Flow<List<IdentityOperation>> = operationsFlow

    override suspend fun getRenameImpact(memberId: Long): MemberOperationImpact? = renameImpacts[memberId]

    override suspend fun getMergeImpact(sourceMemberId: Long, targetMemberId: Long): MergeImpact? =
        mergeImpacts[sourceMemberId to targetMemberId]

    override suspend fun getMemberEventHistories(): List<MemberEventHistory> {
        historiesError?.let { throw it }
        return histories
    }
}

internal class FakeIdentityCommandRepository(private val log: IdentityCallLog) : IdentityCommandRepository {

    var renameError: Exception? = null
    var mergeError: Exception? = null
    var correctError: Exception? = null
    var correctionResult: PendingCorrectionResult = PendingCorrectionResult(correctedCount = 2, skippedCount = 1)
    var mergeResult: MergeResult? = null

    val renameCalls = mutableListOf<Pair<Long, String>>()
    val mergeCalls = mutableListOf<Triple<Long, Long, KeepRoster?>>()
    val correctCalls = mutableListOf<Pair<List<Long>, Long>>()

    override suspend fun renameMember(memberId: Long, newName: String, now: Long): RenameResult {
        renameError?.let { throw it }
        log.add("rename")
        renameCalls += memberId to newName
        return RenameResult(member = member(id = memberId, name = newName))
    }

    override suspend fun mergeMembers(
        sourceMemberId: Long,
        targetMemberId: Long,
        keepRosterOf: KeepRoster?,
        now: Long,
    ): MergeResult {
        mergeError?.let { throw it }
        log.add("merge")
        mergeCalls += Triple(sourceMemberId, targetMemberId, keepRosterOf)
        return mergeResult ?: MergeResult(
            target = member(id = targetMemberId, name = "target-$targetMemberId"),
            transferredWarRecords = 1,
        )
    }

    override suspend fun correctPendingIdentities(
        warMemberIds: List<Long>,
        targetMemberId: Long,
        now: Long,
    ): PendingCorrectionResult {
        correctError?.let { throw it }
        log.add("correct")
        correctCalls += warMemberIds to targetMemberId
        return correctionResult
    }
}

internal class FakeIdentityBackupRepository(private val log: IdentityCallLog) : BackupRepository {

    var backupError: Exception? = null

    override suspend fun autoBackupBeforeDangerousOperation(): AutoBackupInfo? {
        log.add("backup")
        backupError?.let { throw it }
        return AutoBackupInfo(fileName = "pre_identity_test.zip", eventCount = 4, createdAt = IDENTITY_NOW)
    }

    override suspend fun currentLogicalHash(): String = "hash"

    override suspend fun countLocalEvents(): Int = error("身份页测试不导出备份")

    override suspend fun exportBackup(output: OutputStream, appVersion: String): BackupExportResult =
        error("身份页测试不导出备份")

    override suspend fun readBackup(input: InputStream): BackupParseOutcome =
        error("身份页测试不读取备份")

    override suspend fun previewImport(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
    ): BackupImportPreview = error("身份页测试不导入备份")

    override suspend fun importBackup(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
        clearExisting: Boolean,
    ): BackupImportResult = error("身份页测试不导入备份")
}

internal class FakeIdentityMemberRepository(private val initialMembers: List<Member>) : MemberRepository {

    private val membersFlow = MutableStateFlow(initialMembers)

    override fun observeMembers(): Flow<List<Member>> = membersFlow

    override fun observeMemberCount(): Flow<Int> = flowOf(initialMembers.size)

    override suspend fun getById(memberId: Long): Member? = initialMembers.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? = null

    override suspend fun findByCanonicalName(canonicalName: String): Member? = null

    override suspend fun getIdentityCandidates(): List<com.cocwar.next.domain.imports.MemberCandidateProfile> =
        emptyList()

    override suspend fun insertMember(member: Member): Member = error("身份页测试不写成员")

    override suspend fun deleteMember(memberId: Long) {
        error("身份页测试不写成员")
    }
}

internal class FakeIdentityRosterRepository(private val initialRoster: List<RosterMember>) : RosterRepository {

    private val rosterFlow = MutableStateFlow(initialRoster)

    override fun observeRoster(): Flow<List<RosterMember>> = rosterFlow

    override fun observeRosterCount(): Flow<Int> = flowOf(initialRoster.size)

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        initialRoster.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        error("身份页测试不写花名册")
    }

    override suspend fun deleteEntry(memberId: Long) {
        error("身份页测试不写花名册")
    }

    override suspend fun allocateNextSortOrder(): Int = error("身份页测试不分配排序")
}

/** 未使用但保留语义：自动备份失败必须中止写库（测试可注入该异常）。 */
internal fun autoBackupFailure(message: String = "disk full"): Exception =
    AutoBackupFailedException(message)

/** 未使用但保留语义：改名目标名被占用（撤销旧名被占用时由命令仓储抛出）。 */
internal fun nameOccupied(name: String): Exception = MemberNameOccupiedException(name)
