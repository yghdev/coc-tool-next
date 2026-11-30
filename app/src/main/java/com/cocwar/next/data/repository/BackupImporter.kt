package com.cocwar.next.data.repository

import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RecognitionTraceDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupImportResult
import com.cocwar.next.domain.backup.EventsCsvRow
import com.cocwar.next.domain.backup.MembersCsvRow
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.rule.roster.RosterSortOrder
import com.cocwar.next.domain.rule.war.WarAggregateRules
import java.util.UUID

/**
 * 备份导入的写库阶段（PRD FR-8.2 / 8.3），必须在调用方的事务内执行。
 *
 * 顺序：清空（可选）→ 身份解析 → 花名册补缺 → 事件（新增 / 跳过 / 采用备份 / 保留本机）。
 * 任何异常由调用方事务整体回滚；本类不吞异常。
 *
 * 身份解析规则（任务冻结口径）：
 * 1. `成员ID` 命中本机 `Member.key` ⇒ 复用；
 * 2. 否则 `canonicalName` 在本机唯一命中 ⇒ 复用（**不改**本机 key）；
 * 3. 否则新建身份：key = 备份 key（若未被占用）或新 UUID；canonicalName 全局唯一，
 *    必要时按 PRD 4.6.1 规则加后缀（跳过已存在的名字）。
 */
internal class BackupImporter(
    private val warEventDao: WarEventDao,
    private val memberDao: MemberDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val rosterDao: RosterDao,
    private val traceDao: RecognitionTraceDao,
    private val clock: () -> Long,
) {

    suspend fun importInTransaction(
        content: BackupContent,
        adoptBackupEventKeys: Set<String>,
        clearExisting: Boolean,
        matcher: BackupImportMatcher,
    ): BackupImportResult {
        val now = clock()
        if (clearExisting) {
            // PRD FR-8.2 / 8.8：先删 events（级联参战/进攻）再删 members（级联在册）。
            // 溯源图没有外键（FR-7.7 有意不建），必须显式清空，否则旧图会挂到同 key 的新战报上。
            traceDao.all().forEach { traceDao.deleteById(it.traceId) }
            warEventDao.deleteAll()
            memberDao.deleteAll()
        }

        val resolver = IdentityResolver(memberDao = memberDao, now = now)
        resolver.load()

        val usedSortOrders = rosterDao.getAllOrdered().mapTo(HashSet()) { it.sortOrder }
        val rosterMemberIds = rosterDao.getAllOrdered().mapTo(HashSet()) { it.memberId }
        var createdRosterEntries = 0

        // 1) 花名册：只补缺失条目；已在册者不动本地 role/joinedAt/sortOrder（FR-8.2 不静默覆盖）。
        content.roster.filter { it.inRoster }.forEach { row ->
            val memberId = resolver.resolve(row.memberKey, row.nickname)
            if (memberId in rosterMemberIds) return@forEach
            val backupSortOrder = row.sortOrder
            val sortOrder = if (backupSortOrder != null && backupSortOrder !in usedSortOrders) {
                backupSortOrder
            } else {
                RosterSortOrder.next(usedSortOrders.maxOrNull())
            }
            rosterDao.insert(
                RosterEntryEntity(
                    memberId = memberId,
                    role = row.role.wireValue,
                    joinedAt = row.joinedAt,
                    sortOrder = sortOrder,
                ),
            )
            usedSortOrders += sortOrder
            rosterMemberIds += memberId
            createdRosterEntries++
        }

        // 2) 事件：四步匹配 → 新增 / 相同跳过 / 冲突默认保留本机 / adoptKeys 替换。
        val matches = matcher.matchEvents(content)
        var insertedEvents = 0
        var skippedSameEvents = 0
        var adoptedConflictEvents = 0
        var keptLocalConflictEvents = 0

        content.events.forEach { row ->
            val memberRows = content.members
                .filter { it.eventKey == row.eventKey }
                .sortedBy { it.rank }
            when (val match = matches.getValue(row.eventKey)) {
                is BackupEventMatch.New -> {
                    insertEvent(
                        eventId = row.eventKey,
                        externalKey = row.eventKey,
                        row = row,
                        memberRows = memberRows,
                        resolver = resolver,
                        now = now,
                    )
                    insertedEvents++
                }

                is BackupEventMatch.Matched -> {
                    if (match.same) {
                        // PRD FR-8.2：业务字段全等 ⇒ 跳过（幂等的根基）；不解析身份、不写任何数据。
                        skippedSameEvents++
                    } else if (row.eventKey in adoptBackupEventKeys) {
                        // 采用备份替换本机场次：连它的溯源行一起删，避免孤儿行挂到重建后的同 id 战报。
                        traceDao.deleteByEvent(match.local.id)
                        warEventDao.deleteById(match.local.id)
                        insertEvent(
                            eventId = match.local.id,
                            // externalKey 创建后永不修改（PRD 4.2.1）：采用备份时保留本机 externalKey。
                            externalKey = match.local.externalKey,
                            row = row,
                            memberRows = memberRows,
                            resolver = resolver,
                            now = now,
                        )
                        adoptedConflictEvents++
                    } else {
                        keptLocalConflictEvents++
                    }
                }
            }
        }

        return BackupImportResult(
            insertedEvents = insertedEvents,
            skippedSameEvents = skippedSameEvents,
            adoptedConflictEvents = adoptedConflictEvents,
            keptLocalConflictEvents = keptLocalConflictEvents,
            createdMembers = resolver.createdCount,
            createdRosterEntries = createdRosterEntries,
            autoBackupFileName = null,
        )
    }

    /**
     * 插入一场事件与其全部参战/进攻。
     *
     * - [eventId] / [externalKey] 由匹配结果决定：新增时 `id = externalKey = 备份事件ID`；
     *   采用备份时沿用本机 `id` 与本机 `externalKey`；
     * - 汇总按 PRD 6.9 用成员行现算（备份里的派生值可能在旧版本里过期）；
     * - `importedAt` 记为本次导入时刻（PRD 7.8：不备份）。
     */
    private suspend fun insertEvent(
        eventId: String,
        externalKey: String,
        row: EventsCsvRow,
        memberRows: List<MembersCsvRow>,
        resolver: IdentityResolver,
        now: Long,
    ) {
        val warMembers = memberRows.map { memberRow ->
            val memberId = resolver.resolve(memberRow.memberKey, canonicalCandidateOf(memberRow))
            WarMemberWithAttacks(
                warMember = WarMember(
                    eventId = eventId,
                    memberId = memberId,
                    rawName = memberRow.rawName ?: memberRow.playerName,
                    playerName = memberRow.playerName,
                    rank = memberRow.rank,
                    roleSnapshot = memberRow.role,
                    totalStars = memberRow.totalStars,
                    linkStatus = memberRow.linkStatus,
                ),
                attacks = buildList {
                    memberRow.attack1?.let { attack ->
                        add(
                            Attack(
                                warMemberId = PLACEHOLDER_WAR_MEMBER_ID,
                                order = 1,
                                destruction = attack.destruction,
                                opponentRank = attack.opponentRank,
                                rawStars = attack.rawStars,
                            ),
                        )
                    }
                    memberRow.attack2?.let { attack ->
                        add(
                            Attack(
                                warMemberId = PLACEHOLDER_WAR_MEMBER_ID,
                                order = 2,
                                destruction = attack.destruction,
                                opponentRank = attack.opponentRank,
                                rawStars = attack.rawStars,
                            ),
                        )
                    }
                },
            )
        }

        val event = WarEvent(
            id = eventId,
            externalKey = externalKey,
            name = row.eventName,
            type = row.type,
            round = row.round,
            clanTotalStars = row.clanTotalStars,
            clanTotalDestruction = row.clanTotalDestruction,
            isSample = row.isSample,
            createdAt = row.createdAt,
            importedAt = now,
        )
        val summary = WarAggregateRules.recomputeSummary(event, warMembers)
        warEventDao.insert(WarEventMapper.toEntity(summary))

        warMembers.forEach { memberWithAttacks ->
            val persistedWarMemberId = warMemberDao.insert(
                WarMemberMapper.toEntity(memberWithAttacks.warMember),
            )
            memberWithAttacks.attacks.forEach { attack ->
                attackDao.insert(AttackMapper.toEntity(attack.copy(warMemberId = persistedWarMemberId)))
            }
        }
    }

    /** 新身份推荐名：PRD 7.2 缺「原始名字」列时按「成员名」兜底。 */
    private fun canonicalCandidateOf(row: MembersCsvRow): String = row.rawName ?: row.playerName

    /**
     * 事务内身份解析器：先加载本机全部身份，再按「key → 名称唯一 → 新建」解析。
     *
     * 同一事务中重复出现的身份（多场/成员行+在册行）只创建一次。
     */
    private class IdentityResolver(
        private val memberDao: MemberDao,
        private val now: Long,
    ) {

        private val keyToId = mutableMapOf<String, Long>()
        private val usedKeys = mutableSetOf<String>()
        private val nameCounts = mutableMapOf<String, Int>()
        private val nameToId = mutableMapOf<String, Long>()
        /** 加载时本机恰好唯一的名字 → id（只有这种才允许按名字复用，避免合并同名两人）。 */
        private val preexistingUniqueNameToId = mutableMapOf<String, Long>()
        /** 本次事务中无 key 的行用过的推荐名 → 已解析身份（旧备份同名多行视为同一人）。 */
        private val aliasNameToId = mutableMapOf<String, Long>()

        var createdCount: Int = 0
            private set

        suspend fun load() {
            memberDao.getAllOrdered().forEach { member ->
                keyToId[member.key] = member.id
                usedKeys += member.key
                nameCounts[member.canonicalName] = (nameCounts[member.canonicalName] ?: 0) + 1
                nameToId[member.canonicalName] = member.id
            }
            nameCounts.forEach { (name, count) ->
                if (count == 1) preexistingUniqueNameToId[name] = nameToId.getValue(name)
            }
        }

        suspend fun resolve(memberKey: String?, preferredName: String): Long {
            val key = memberKey?.takeIf { it.isNotBlank() }
            if (key != null) {
                keyToId[key]?.let { return it }
                // key 未命中：本机 canonicalName 唯一命中则复用（不改本机 key，跨设备兜底）。
                preexistingUniqueNameToId[preferredName]?.let { id ->
                    keyToId[key] = id
                    return id
                }
            } else {
                aliasNameToId[preferredName]?.let { return it }
                preexistingUniqueNameToId[preferredName]?.let { id ->
                    aliasNameToId[preferredName] = id
                    return id
                }
            }

            // 同名允许：备份里的名字原样恢复，不再自动加 1/2 后缀。
            val canonicalName = preferredName
            val newKey = key?.takeIf { it !in usedKeys } ?: UUID.randomUUID().toString()
            val newId = memberDao.insert(
                MemberEntity(key = newKey, canonicalName = canonicalName, createdAt = now),
            )
            keyToId[newKey] = newId
            usedKeys += newKey
            nameCounts[canonicalName] = 1
            nameToId[canonicalName] = newId
            if (key == null) aliasNameToId[preferredName] = newId
            createdCount++
            return newId
        }
    }

    private companion object {
        /** 写路径占位：真实 `war_member_id` 只有插入参战记录后才知道（Domain 约束要求 > 0）。 */
        const val PLACEHOLDER_WAR_MEMBER_ID: Long = Long.MAX_VALUE
    }
}
