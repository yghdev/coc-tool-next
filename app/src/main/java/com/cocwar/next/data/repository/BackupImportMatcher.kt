package com.cocwar.next.data.repository

import com.cocwar.next.data.local.dao.AttackDao
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.dao.WarEventDao
import com.cocwar.next.data.local.dao.WarMemberDao
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupEventConflict
import com.cocwar.next.domain.backup.BackupImportPreview
import com.cocwar.next.domain.backup.EventsCsvRow
import com.cocwar.next.domain.rule.naming.WarNaming

/**
 * 导入匹配（PRD FR-8.2 四步规则）与预览统计。
 *
 * 四步顺序不可换：
 * 1. `externalKey` 命中本机（常规路径，v3.1 起创建即写死）；
 * 2. 本机 `WarEvent.id == 备份事件ID`（旧版本导出）；
 * 3. 同 `type` + `createdAt` 精确到秒 + 两边都是标准 SAABBCC 且相等（旧备份兜底）；
 * 4. 都不命中 ⇒ 新增。
 *
 * 命中后「业务字段全等 ⇒ 跳过（幂等）」否则「冲突 ⇒ 默认保留本机」。
 * 本类只读本地数据，不写库（预览安全性由接口约定保证）。
 */
internal class BackupImportMatcher(
    private val warEventDao: WarEventDao,
    private val memberDao: MemberDao,
    private val warMemberDao: WarMemberDao,
    private val attackDao: AttackDao,
    private val rosterDao: RosterDao,
) {

    /** 按 `content.events` 顺序返回每个事件ID的匹配结果。 */
    suspend fun matchEvents(content: BackupContent): Map<String, BackupEventMatch> {
        val backupCanonical = CanonicalEventFactory.fromBackup(content)
        val matches = LinkedHashMap<String, BackupEventMatch>()
        content.events.forEach { row ->
            val local = matchOne(row)
            matches[row.eventKey] = if (local == null) {
                BackupEventMatch.New
            } else {
                val same = CanonicalEventFactory.sameEvent(
                    canonicalLocal(local),
                    backupCanonical.getValue(row.eventKey),
                )
                BackupEventMatch.Matched(local = local, same = same)
            }
        }
        return matches
    }

    suspend fun preview(
        content: BackupContent,
        adoptBackupEventKeys: Set<String> = emptySet(),
    ): BackupImportPreview {
        val warnings = mutableListOf<String>()
        if (content.events.isEmpty()) {
            warnings += "备份中没有战报数据，无法导入（PRD FR-8.2）"
        }
        content.formatVersionWarning?.let { warnings += it }
        val metaCounts = content.meta?.counts
        val actualCounts = content.counts
        if (metaCounts != null && metaCounts != actualCounts) {
            warnings += "备份 meta.json 的统计（场次 ${metaCounts.events} / 成员行 ${metaCounts.members} / " +
                "花名册 ${metaCounts.roster}）与内容（场次 ${actualCounts.events} / 成员行 " +
                "${actualCounts.members} / 花名册 ${actualCounts.roster}）不一致，以内容为准"
        }
        if (adoptBackupEventKeys.isNotEmpty()) {
            warnings += "已选择将 ${adoptBackupEventKeys.size} 场冲突替换为备份内容"
        }

        val backupCanonical = CanonicalEventFactory.fromBackup(content)
        var newEventCount = 0
        var sameEventCount = 0
        val conflicts = mutableListOf<BackupEventConflict>()
        content.events.forEach { row ->
            val local = matchOne(row)
            if (local == null) {
                newEventCount++
            } else {
                val localCanonical = canonicalLocal(local)
                val backupEvent = backupCanonical.getValue(row.eventKey)
                if (CanonicalEventFactory.sameEvent(localCanonical, backupEvent)) {
                    sameEventCount++
                } else {
                    conflicts += BackupEventConflict(
                        externalKey = row.eventKey,
                        eventName = row.eventName,
                        local = CanonicalEventFactory.summaryOf(localCanonical),
                        backup = CanonicalEventFactory.summaryOf(backupEvent),
                    )
                }
            }
        }

        val estimate = BackupMemberEstimator.estimate(
            content = content,
            localMembers = memberDao.getAllOrdered(),
            localRoster = rosterDao.getAllOrdered(),
        )
        warnings += estimate.warnings
        return BackupImportPreview(
            newEventCount = newEventCount,
            sameEventCount = sameEventCount,
            conflicts = conflicts,
            newMemberCount = estimate.newMemberCount,
            newRosterEntryCount = estimate.newRosterEntryCount,
            warnings = warnings,
        )
    }

    /** 四步匹配（FR-8.2）；找不到返回 null，表示「新增」。 */
    suspend fun matchOne(row: EventsCsvRow): WarEventEntity? {
        // 步骤 1：备份事件ID = 本机 externalKey。
        warEventDao.getByExternalKey(row.eventKey)?.let { return it }
        // 步骤 2：本机 id == 备份事件ID（旧写法，兼容）。
        warEventDao.getById(row.eventKey)?.let { return it }
        // 步骤 3：同类型 + createdAt 精确到秒 + 两边标准 SAABBCC 相等（任一非标准则不算命中）。
        val standardName = WarNaming.parse(row.eventName) ?: return null
        val secondStart = row.createdAt - row.createdAt % 1000L
        return warEventDao
            .getByTypeAndCreatedAtRange(row.type.wireValue, secondStart, secondStart + 1000L)
            .firstOrNull { local -> WarNaming.parse(local.name) == standardName }
    }

    /** 本机事件的业务字段规范快照（成员按 rank 升序）。 */
    suspend fun canonicalLocal(event: WarEventEntity): CanonicalEvent {
        val warMembers = warMemberDao.getByEvent(event.id)
        val attacks = attackDao.getByEvent(event.id)
        val memberKeys = warMembers
            .map { it.memberId }
            .distinct()
            .mapNotNull { memberId -> memberDao.getById(memberId)?.let { memberId to it.key } }
            .toMap()
        return CanonicalEventFactory.fromLocal(event, warMembers, attacks, memberKeys)
    }
}

/** 单个备份事件的匹配结果。 */
internal sealed interface BackupEventMatch {

    /** 匹配到本机事件；[same] = 业务字段全等（幂等跳过）。 */
    data class Matched(val local: WarEventEntity, val same: Boolean) : BackupEventMatch

    /** 无匹配 ⇒ 新增（步骤 4）。 */
    data object New : BackupEventMatch
}

/**
 * 预览统计「新成员 / 花名册新增」的估算（PRD FR-8.2）。
 *
 * 身份 token：有 `成员ID` 用 key，缺失时按名字兜底（4.6.3）——与导入时的解析规则保持一致，
 * 但这里只估算数量、不创建任何东西。
 */
internal object BackupMemberEstimator {

    data class Estimate(
        val newMemberCount: Int,
        val newRosterEntryCount: Int,
        val warnings: List<String>,
    )

    fun estimate(
        content: BackupContent,
        localMembers: List<MemberEntity>,
        localRoster: List<RosterEntryEntity>,
    ): Estimate {
        val localKeys = localMembers.mapTo(HashSet()) { it.key }
        val keyToId = localMembers.associate { it.key to it.id }
        val nameCounts = localMembers.groupingBy { it.canonicalName }.eachCount()
        val uniqueNameToId = localMembers
            .filter { nameCounts[it.canonicalName] == 1 }
            .associate { it.canonicalName to it.id }
        val rosterMemberIds = localRoster.mapTo(HashSet()) { it.memberId }

        val newMemberTokens = linkedSetOf<String>()

        fun tokenOf(memberKey: String?, name: String): String? {
            val key = memberKey?.takeIf { it.isNotBlank() }
            return if (key != null) {
                if (key in localKeys) null else key
            } else {
                if (uniqueNameToId.containsKey(name)) null else "name:$name"
            }
        }

        // token 覆盖成员行 + 在册行：同一身份在两张表出现只算一次。
        content.members.forEach { row -> tokenOf(row.memberKey, row.playerName)?.let(newMemberTokens::add) }
        content.roster.filter { it.inRoster }.forEach { row ->
            tokenOf(row.memberKey, row.nickname)?.let(newMemberTokens::add)
        }

        // 花名册新增：token 对应身份已在本地在册 ⇒ 不算；否则算新增一条。
        val newRosterTokens = linkedSetOf<String>()
        content.roster.filter { it.inRoster }.forEach { row ->
            val key = row.memberKey?.takeIf { it.isNotBlank() }
            val existingId = if (key != null) keyToId[key] else uniqueNameToId[row.nickname]
            val token = key ?: "name:${row.nickname}"
            if (existingId == null || existingId !in rosterMemberIds) {
                newRosterTokens += token
            }
        }

        val keylessMembers = content.members.count { it.memberKey.isNullOrBlank() }
        val keylessRoster = content.roster.count { it.inRoster && it.memberKey.isNullOrBlank() }
        val warnings = buildList {
            if (keylessMembers > 0) {
                add("备份中 $keylessMembers 行成员缺少「成员ID」，将按名字匹配/新建身份（旧版本备份）")
            }
            if (keylessRoster > 0) {
                add("备份中 $keylessRoster 条在册记录缺少「成员ID」，将按昵称匹配")
            }
        }

        return Estimate(
            newMemberCount = newMemberTokens.size,
            newRosterEntryCount = newRosterTokens.size,
            warnings = warnings,
        )
    }
}
