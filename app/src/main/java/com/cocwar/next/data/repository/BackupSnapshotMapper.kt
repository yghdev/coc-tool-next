package com.cocwar.next.data.repository

import com.cocwar.next.data.local.entity.AttackEntity
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.data.local.entity.WarMemberEntity
import com.cocwar.next.domain.backup.BackupAttackRow
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupEventSummary
import com.cocwar.next.domain.backup.EventsCsvRow
import com.cocwar.next.domain.backup.MembersCsvRow
import com.cocwar.next.domain.backup.RosterCsvRow
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.war.WarAggregateRules

/**
 * 导出路径的 DB → 备份行模型映射（PRD 7.2 / 7.8）。
 *
 * 行序按主键升序（调用方用 DAO 的 `getAllOrdered()`）：
 * `events` 按 `war_events.id`、成员行按 `war_members.id`、花名册按 `member_id`。
 * 这样同一份数据每次导出的三张 CSV 字节稳定（FR-8.1 验收）。
 *
 * 成员行写入 `成员ID = Member.key`（稳定键，不是自增主键，PRD 7.7）；`war` 必写两刀
 * （DB 缺行时补 `destruction=0` 占位，PRD 7.2），`league` 只写第一刀。
 */
internal object BackupSnapshotMapper {

    fun toContent(
        events: List<WarEventEntity>,
        members: List<MemberEntity>,
        warMembers: List<WarMemberEntity>,
        attacks: List<AttackEntity>,
        roster: List<RosterEntryEntity>,
    ): BackupContent {
        val externalKeyById = events.associate { it.id to it.externalKey }
        val typeById = events.associate { it.id to requireWarType(it.type) }
        val memberById = members.associateBy { it.id }
        val attacksByWarMemberId = attacks.groupBy { it.warMemberId }

        val eventRows = events.map { entity ->
            EventsCsvRow(
                eventKey = entity.externalKey,
                eventName = entity.name,
                type = requireWarType(entity.type),
                round = entity.round,
                clanTotalStars = entity.clanTotalStars,
                clanTotalDestruction = entity.clanTotalDestruction,
                isSample = entity.isSample,
                createdAt = entity.createdAt,
            )
        }

        val memberRows = warMembers.map { warMember ->
            val eventKey = externalKeyById[warMember.eventId] ?: error(
                "参战记录 ${warMember.id} 引用了不存在的事件 ${warMember.eventId}",
            )
            val (attack1, attack2) = attackSlots(
                typeById.getValue(warMember.eventId),
                attacksByWarMemberId[warMember.id].orEmpty(),
            )
            MembersCsvRow(
                eventKey = eventKey,
                rank = warMember.rank,
                playerName = warMember.playerName,
                role = requireRole(warMember.roleSnapshot),
                totalStars = warMember.totalStars,
                attack1 = attack1,
                attack2 = attack2,
                memberKey = memberById[warMember.memberId]?.key,
                rawName = warMember.rawName,
                linkStatus = LinkStatus.fromWireOrDefault(warMember.linkStatus),
            )
        }

        val rosterRows = roster.map { entry ->
            val member = requireNotNull(memberById[entry.memberId]) {
                "在册记录 ${entry.memberId} 引用了不存在的成员身份"
            }
            RosterCsvRow(
                nickname = member.canonicalName,
                role = requireRole(entry.role),
                inRoster = true,
                joinedAt = entry.joinedAt,
                memberKey = member.key,
                sortOrder = entry.sortOrder,
            )
        }

        return BackupContent(
            events = eventRows,
            members = memberRows,
            roster = rosterRows,
            meta = null,
        )
    }

    /** `war` 两刀（缺行补空刀占位）、`league` 一刀（PRD 7.2 / FR-1.3）。 */
    private fun attackSlots(
        type: WarType,
        attacks: List<AttackEntity>,
    ): Pair<BackupAttackRow?, BackupAttackRow?> {
        val byOrder = attacks.associateBy { it.attackOrder }
        val placeholder = BackupAttackRow(destruction = 0, opponentRank = null, rawStars = null)
        return when (type) {
            WarType.WAR -> Pair(byOrder[1]?.toBackupRow() ?: placeholder, byOrder[2]?.toBackupRow() ?: placeholder)
            WarType.LEAGUE -> Pair(byOrder[1]?.toBackupRow() ?: placeholder, null)
        }
    }

    private fun AttackEntity.toBackupRow(): BackupAttackRow = BackupAttackRow(
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    private fun requireRole(wire: String): Role = requireNotNull(Role.fromWire(wire)) {
        "职位出现非法取值：$wire（PRD 4.2.5 只允许 leader/coLeader/elder/member）"
    }

    private fun requireWarType(wire: String): WarType = requireNotNull(WarType.fromWire(wire)) {
        "战报类型出现非法取值：$wire（PRD 4.2.1 只允许 war / league）"
    }
}

// ---------------------------------------------------------------------------
// 业务字段规范快照：判断「本机与备份内容是否相同」（PRD FR-8.2 / 7.8）
// ---------------------------------------------------------------------------

/** 一次进攻的业务字段（不含内部 id）。 */
internal data class CanonicalAttack(
    val destruction: Int,
    val opponentRank: Int?,
    val rawStars: Int?,
)

/** 一条参战记录的业务字段（不含内部 id 与 importedAt）。 */
internal data class CanonicalMember(
    val rank: Int,
    val playerName: String,
    val rawName: String,
    val role: Role,
    val totalStars: Int,
    val linkStatus: LinkStatus,
    /** 本机是 `Member.key`；备份行缺列时为 null（比较时视为通配）。 */
    val memberKey: String?,
    val attacks: Map<Int, CanonicalAttack>,
)

/** 一场战报的业务字段；汇总值由成员行按 PRD 6.9 现算，保证两侧同一口径。 */
internal data class CanonicalEvent(
    val name: String,
    val type: WarType,
    val round: Int,
    val isSample: Boolean,
    val createdAt: Long,
    val clanTotalStars: Int,
    val clanTotalDestruction: String,
    val members: List<CanonicalMember>,
)

internal object CanonicalEventFactory {

    /** 备份内容 → 每个 `eventKey` 的规范快照（成员行按 `rank` 升序）。 */
    fun fromBackup(content: BackupContent): Map<String, CanonicalEvent> {
        val memberRowsByEvent = content.members.groupBy { it.eventKey }
        return content.events.associate { row ->
            val memberRows = memberRowsByEvent[row.eventKey].orEmpty().sortedBy { it.rank }
            row.eventKey to build(
                name = row.eventName,
                type = row.type,
                round = row.round,
                isSample = row.isSample,
                createdAt = row.createdAt,
                members = memberRows.map { member ->
                    CanonicalMember(
                        rank = member.rank,
                        playerName = member.playerName,
                        // PRD 7.2 缺列兜底：缺「原始名字」时同「成员名」。
                        rawName = member.rawName ?: member.playerName,
                        role = member.role,
                        totalStars = member.totalStars,
                        linkStatus = member.linkStatus,
                        memberKey = member.memberKey,
                        attacks = buildMap {
                            member.attack1?.let { put(1, it.toCanonical()) }
                            member.attack2?.let { put(2, it.toCanonical()) }
                        },
                    )
                },
            )
        }
    }

    /** 本机事件 → 规范快照（成员行按 `rank` 升序）。 */
    fun fromLocal(
        event: WarEventEntity,
        warMembers: List<WarMemberEntity>,
        attacks: List<AttackEntity>,
        memberKeys: Map<Long, String>,
    ): CanonicalEvent {
        val attacksByWarMemberId = attacks.groupBy { it.warMemberId }
        val members = warMembers.sortedBy { it.rank }.map { warMember ->
            CanonicalMember(
                rank = warMember.rank,
                playerName = warMember.playerName,
                rawName = warMember.rawName,
                role = requireNotNull(Role.fromWire(warMember.roleSnapshot)) {
                    "职位出现非法取值：${warMember.roleSnapshot}"
                },
                totalStars = warMember.totalStars,
                linkStatus = LinkStatus.fromWireOrDefault(warMember.linkStatus),
                memberKey = memberKeys[warMember.memberId],
                attacks = attacksByWarMemberId[warMember.id].orEmpty()
                    .associate { it.attackOrder to it.toCanonical() },
            )
        }
        return build(
            name = event.name,
            type = requireNotNull(WarType.fromWire(event.type)) { "战报类型出现非法取值：${event.type}" },
            round = event.round,
            isSample = event.isSample,
            createdAt = event.createdAt,
            members = members,
        )
    }

    /**
     * 业务字段全等判定（PRD FR-8.2「内容相同」）：
     * 事件字段 + 逐成员字段 + 进攻字段；`memberKey` 在备份缺列时视为通配（旧备份兜底），
     * 内部自增 id 与 `importedAt` 不参与（PRD 7.8）。
     */
    fun sameEvent(local: CanonicalEvent, backup: CanonicalEvent): Boolean {
        if (local.name != backup.name ||
            local.type != backup.type ||
            local.round != backup.round ||
            local.isSample != backup.isSample ||
            local.createdAt != backup.createdAt ||
            local.clanTotalStars != backup.clanTotalStars ||
            local.clanTotalDestruction != backup.clanTotalDestruction ||
            local.members.size != backup.members.size
        ) {
            return false
        }
        return local.members.zip(backup.members).all { (localMember, backupMember) ->
            localMember.rank == backupMember.rank &&
                localMember.playerName == backupMember.playerName &&
                localMember.rawName == backupMember.rawName &&
                localMember.role == backupMember.role &&
                localMember.totalStars == backupMember.totalStars &&
                localMember.linkStatus == backupMember.linkStatus &&
                localMember.attacks == backupMember.attacks &&
                (backupMember.memberKey == null || backupMember.memberKey == localMember.memberKey)
        }
    }

    fun summaryOf(event: CanonicalEvent): BackupEventSummary = BackupEventSummary(
        type = event.type,
        createdAt = event.createdAt,
        clanTotalStars = event.clanTotalStars,
        memberCount = event.members.size,
    )

    private fun build(
        name: String,
        type: WarType,
        round: Int,
        isSample: Boolean,
        createdAt: Long,
        members: List<CanonicalMember>,
    ): CanonicalEvent {
        // PRD 6.9：汇总由同一函数现算，不用备份/本机里可能过期的派生值。
        val domainMembers = members.mapIndexed { index, member ->
            WarMember(
                eventId = CANONICAL_EVENT_ID,
                memberId = index + 1L,
                rawName = member.rawName,
                playerName = member.playerName,
                rank = member.rank,
                roleSnapshot = member.role,
                totalStars = member.totalStars,
                linkStatus = member.linkStatus,
            )
        }
        val domainAttacks = members.flatMap { member ->
            member.attacks.map { (order, attack) ->
                Attack(
                    warMemberId = 1L,
                    order = order,
                    destruction = attack.destruction,
                    opponentRank = attack.opponentRank,
                    rawStars = attack.rawStars,
                )
            }
        }
        return CanonicalEvent(
            name = name,
            type = type,
            round = round,
            isSample = isSample,
            createdAt = createdAt,
            clanTotalStars = WarAggregateRules.sumValidContributions(domainMembers),
            clanTotalDestruction = WarAggregateRules.formatClanTotalDestruction(domainAttacks),
            members = members,
        )
    }

    private fun BackupAttackRow.toCanonical(): CanonicalAttack = CanonicalAttack(
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    private fun AttackEntity.toCanonical(): CanonicalAttack = CanonicalAttack(
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    /** 规范快照用的假 eventId（只用于构造纯领域对象，不落库）。 */
    private const val CANONICAL_EVENT_ID: String = "canonical"
}
