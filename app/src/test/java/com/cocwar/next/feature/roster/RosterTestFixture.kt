package com.cocwar.next.feature.roster

import com.cocwar.next.domain.backup.AutoBackupInfo
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupExportResult
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.BackupParseOutcome
import com.cocwar.next.domain.backup.BackupRepository
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberDetailData
import com.cocwar.next.domain.repository.MemberDetailRepository
import com.cocwar.next.domain.repository.MemberMonthData
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterAddResult
import com.cocwar.next.domain.roster.RosterRemovedSnapshot
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterReplaceResult
import com.cocwar.next.domain.roster.RosterRestoreResult
import com.cocwar.next.domain.rule.stats.MemberStatsCalculator
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * 花名册测试 fixture：共享内存状态 + 四个仓库 fake。
 *
 * fake 的写行为刻意模仿真实事务的「效果」（超 50 拒绝、移出快照、撤销占用冲突等），
 * 让 ViewModel 测试覆盖 UI 流程与其对应的领域规则；期望值来自 PRD FR-6。
 */
internal const val ROSTER_NOW: Long = 1_760_000_000_000L

internal class RosterTestStore(
    roster: List<RosterMember> = emptyList(),
    members: List<Member> = emptyList(),
) {
    val roster = MutableStateFlow(roster)
    val members = MutableStateFlow(members)
    var nextMemberId: Long = (members.maxOfOrNull { it.id } ?: 0L) + 1L
    var nextSortOrder: Int = (roster.maxOfOrNull { it.entry.sortOrder } ?: 0) + 1024
}

internal fun rosterMember(
    id: Long,
    name: String,
    role: Role = Role.MEMBER,
    sortOrder: Int = (id * 1024).toInt(),
    joinedAt: Long? = ROSTER_NOW,
): RosterMember = RosterMember(
    member = Member(
        id = id,
        key = "member-key-$id",
        canonicalName = name,
        createdAt = ROSTER_NOW,
    ),
    entry = RosterEntry(
        memberId = id,
        role = role,
        joinedAt = joinedAt,
        sortOrder = sortOrder,
    ),
)

internal class FakeRosterRepository(private val store: RosterTestStore) : RosterRepository {

    /** 读流失败次数（用于 retry 测试）：第一次订阅抛错，retry 后成功。 */
    var remainingReadFailures: Int = 0

    override fun observeRoster(): Flow<List<RosterMember>> = flow {
        if (remainingReadFailures > 0) {
            remainingReadFailures -= 1
            throw IllegalStateException("花名册读取失败")
        }
        store.roster.collect { roster -> emit(roster) }
    }

    override fun observeRosterCount(): Flow<Int> = store.roster.map { it.size }

    override suspend fun getEntry(memberId: Long): RosterEntry? =
        store.roster.value.firstOrNull { it.member.id == memberId }?.entry

    override suspend fun upsertEntry(entry: RosterEntry) {
        store.roster.value = store.roster.value.map { row ->
            if (row.member.id == entry.memberId) RosterMember(row.member, entry) else row
        }
    }

    override suspend fun deleteEntry(memberId: Long) {
        store.roster.value = store.roster.value.filterNot { it.member.id == memberId }
    }

    override suspend fun allocateNextSortOrder(): Int = store.nextSortOrder
}

internal class FakeMemberRepository(private val store: RosterTestStore) : MemberRepository {

    override fun observeMembers(): Flow<List<Member>> = store.members

    override fun observeMemberCount(): Flow<Int> = store.members.map { it.size }

    override suspend fun getById(memberId: Long): Member? =
        store.members.value.firstOrNull { it.id == memberId }

    override suspend fun getByKey(key: String): Member? =
        store.members.value.firstOrNull { it.key == key }

    override suspend fun findByCanonicalName(canonicalName: String): Member? =
        store.members.value.firstOrNull { it.canonicalName == canonicalName }

    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> = emptyList()

    override suspend fun insertMember(member: Member): Member {
        val persisted = member.copy(id = store.nextMemberId++)
        store.members.value = store.members.value + persisted
        return persisted
    }

    override suspend fun deleteMember(memberId: Long) {
        store.members.value = store.members.value.filterNot { it.id == memberId }
    }
}

internal class FakeRosterCommandRepository(private val store: RosterTestStore) : RosterCommandRepository {

    var failAddWith: Throwable? = null
    var failRestoreWith: Throwable? = null
    var failReplaceWith: Throwable? = null
    var failRoleUpdateWith: Throwable? = null
    var addCalls: Int = 0
    var removeCalls: Int = 0
    var restoreCalls: Int = 0
    var replaceCalls: Int = 0
    var roleUpdates: MutableList<Pair<Long, Role>> = mutableListOf()
    var removedSnapshots: MutableList<RosterRemovedSnapshot> = mutableListOf()

    override suspend fun addMembers(plan: RosterAddPlan, now: Long): RosterAddResult {
        addCalls += 1
        failAddWith?.let { throw it }
        val current = store.roster.value.size
        if (current + plan.netNewCount > 50) {
            throw RosterLimitExceededException(limit = 50, currentCount = current, requestedCount = plan.netNewCount)
        }
        var created = 0
        var added = 0
        plan.targets.forEach { target ->
            val member = target.existingMemberId?.let { memberId ->
                store.members.value.firstOrNull { it.id == memberId }
                    ?: error("复用身份不存在：$memberId")
            } ?: Member(
                id = store.nextMemberId++,
                key = "member-key-new-$created",
                canonicalName = target.name,
                createdAt = now,
            ).also {
                created += 1
                store.members.value = store.members.value + it
            }
            if (store.roster.value.any { it.member.id == member.id }) return@forEach
            val sortOrder = store.nextSortOrder
            store.nextSortOrder += 1024
            store.roster.value = store.roster.value + RosterMember(
                member = member,
                entry = RosterEntry(
                    memberId = member.id,
                    role = Role.MEMBER,
                    joinedAt = now,
                    sortOrder = sortOrder,
                ),
            )
            added += 1
        }
        return RosterAddResult(addedCount = added, createdMemberCount = created)
    }

    override suspend fun updateRole(memberId: Long, role: Role) {
        failRoleUpdateWith?.let { throw it }
        roleUpdates += memberId to role
        store.roster.value = store.roster.value.map { row ->
            if (row.member.id == memberId) {
                RosterMember(row.member, row.entry.copy(role = role))
            } else {
                row
            }
        }
    }

    override suspend fun removeMember(memberId: Long): RosterRemovedSnapshot {
        removeCalls += 1
        val row = store.roster.value.firstOrNull { it.member.id == memberId }
            ?: error("在册记录不存在：$memberId")
        store.roster.value = store.roster.value.filterNot { it.member.id == memberId }
        val snapshot = RosterRemovedSnapshot(
            memberId = row.member.id,
            memberName = row.member.canonicalName,
            role = row.entry.role,
            joinedAt = row.entry.joinedAt,
            sortOrder = row.entry.sortOrder,
        )
        removedSnapshots += snapshot
        return snapshot
    }

    override suspend fun restoreMember(snapshot: RosterRemovedSnapshot): RosterRestoreResult {
        restoreCalls += 1
        failRestoreWith?.let { throw it }
        val member = store.members.value.firstOrNull { it.id == snapshot.memberId }
            ?: error("Member 不存在：${snapshot.memberId}")
        val adjusted = store.roster.value.any { it.entry.sortOrder == snapshot.sortOrder }
        val sortOrder = if (!adjusted) {
            snapshot.sortOrder
        } else {
            nearestFreeSortOrder(snapshot.sortOrder)
        }
        val entry = RosterEntry(
            memberId = snapshot.memberId,
            role = snapshot.role,
            joinedAt = snapshot.joinedAt,
            sortOrder = sortOrder,
        )
        store.roster.value = store.roster.value + RosterMember(member, entry)
        return RosterRestoreResult(entry = entry, sortOrderAdjusted = adjusted)
    }

    private fun nearestFreeSortOrder(desired: Int): Int {
        val occupied = store.roster.value.map { it.entry.sortOrder }.toSet()
        var candidate = desired
        while (candidate in occupied) candidate += 1024
        return candidate
    }

    override suspend fun replaceRoster(plan: RosterReplacePlan, now: Long): RosterReplaceResult {
        replaceCalls += 1
        failReplaceWith?.let { throw it }
        var created = 0
        plan.toAdd.forEach { entry ->
            val existing = store.members.value.firstOrNull { it.canonicalName == entry.name }
            val member = existing ?: Member(
                id = store.nextMemberId++,
                key = "member-key-batch-$created",
                canonicalName = entry.name,
                createdAt = now,
            ).also {
                created += 1
                store.members.value = store.members.value + it
            }
            val sortOrder = store.nextSortOrder
            store.nextSortOrder += 1024
            store.roster.value = store.roster.value + RosterMember(
                member = member,
                entry = RosterEntry(
                    memberId = member.id,
                    role = entry.role,
                    joinedAt = now,
                    sortOrder = sortOrder,
                ),
            )
        }
        plan.roleChanges.forEach { change ->
            store.roster.value = store.roster.value.map { row ->
                if (row.member.id == change.member.id) {
                    RosterMember(row.member, row.entry.copy(role = change.to))
                } else {
                    row
                }
            }
        }
        val removedIds = plan.toRemove.map { it.member.id }.toSet()
        if (removedIds.isNotEmpty()) {
            store.roster.value = store.roster.value.filterNot { it.member.id in removedIds }
        }
        return RosterReplaceResult(
            addedCount = plan.toAdd.size,
            removedCount = plan.toRemove.size,
            roleChangedCount = plan.roleChanges.size,
            createdMemberCount = created,
        )
    }
}

internal class FakeMemberDetailRepository(
    private val store: RosterTestStore,
) : MemberDetailRepository {

    val details = mutableMapOf<Long, MemberDetailData>()
    var failWith: Throwable? = null

    override suspend fun getDetail(memberId: Long): MemberDetailData? {
        failWith?.let { throw it }
        return details[memberId]
    }

    override fun observeMemberMonth(
        memberId: Long,
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<MemberMonthData?> {
        val stats = MemberStatsCalculator.calculateForMember(
            memberId = memberId,
            type = type,
            details = emptyList(),
            totalEventCount = 0,
            member = store.members.value.firstOrNull { it.id == memberId },
            roster = store.roster.value,
        )
        return flowOf(stats?.let { MemberMonthData(stats = it, totalEventCount = 0) })
    }
}

/** 测试脚手架：共享状态 + 四个 fake + 固定时钟的 ViewModel 工厂。 */
internal class RosterTestHarness(
    roster: List<RosterMember> = emptyList(),
    members: List<Member> = roster.map { it.member },
) {
    val store = RosterTestStore(roster = roster, members = members)
    val rosterRepository = FakeRosterRepository(store)
    val memberRepository = FakeMemberRepository(store)
    val commandRepository = FakeRosterCommandRepository(store)
    val detailRepository = FakeMemberDetailRepository(store)
    val backupRepository = FakeBackupRepository()

    fun viewModel(): RosterViewModel = RosterViewModel(
        rosterRepository = rosterRepository,
        memberRepository = memberRepository,
        rosterCommandRepository = commandRepository,
        backupRepository = backupRepository,
        nowMillis = { ROSTER_NOW },
    )
}

/** 备份 fake：批量更新前必须调用 autoBackup，失败注入用于验证 FR-8.8 中止。 */
internal class FakeBackupRepository : BackupRepository {

    var autoBackupCalls: Int = 0
    var autoBackupFailure: Throwable? = null
    var onBackup: (() -> Unit)? = null

    override suspend fun autoBackupBeforeDangerousOperation(): AutoBackupInfo? {
        autoBackupCalls += 1
        onBackup?.invoke()
        autoBackupFailure?.let { throw it }
        return null
    }

    override suspend fun currentLogicalHash(): String = "hash"

    override suspend fun countLocalEvents(): Int = 0

    override suspend fun exportBackup(output: OutputStream, appVersion: String): BackupExportResult =
        error("花名册测试不导出备份")

    override suspend fun readBackup(input: InputStream): BackupParseOutcome =
        error("花名册测试不读取备份")

    override suspend fun previewImport(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
    ): BackupImportPreview = error("花名册测试不预览导入")

    override suspend fun importBackup(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
        clearExisting: Boolean,
    ): BackupImportResult = error("花名册测试不导入备份")
}

internal fun memberDetail(
    member: Member,
    rosterEntry: RosterEntry?,
    warRecordCount: Int = 3,
    firstWarCreatedAt: Long? = null,
    pendingWarRecordCount: Int = 0,
): MemberDetailData = MemberDetailData(
    member = member,
    rosterEntry = rosterEntry,
    warRecordCount = warRecordCount,
    firstWarCreatedAt = firstWarCreatedAt,
    pendingWarRecordCount = pendingWarRecordCount,
)
