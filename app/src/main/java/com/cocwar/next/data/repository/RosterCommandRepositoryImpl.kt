package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import androidx.room.withTransaction
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.local.dao.RosterDao
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.repository.RosterCommandRepository
import com.cocwar.next.domain.repository.RosterLimitExceededException
import com.cocwar.next.domain.roster.RosterAddPlan
import com.cocwar.next.domain.roster.RosterAddResult
import com.cocwar.next.domain.roster.RosterAddTarget
import com.cocwar.next.domain.roster.RosterRemovedSnapshot
import com.cocwar.next.domain.roster.RosterReplacePlan
import com.cocwar.next.domain.roster.RosterReplaceResult
import com.cocwar.next.domain.roster.RosterRestoreResult
import com.cocwar.next.domain.rule.roster.RosterSortOrder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 花名册写路径实现（PRD FR-6.2 / 6.3 / 6.4 / 6.8）。
 *
 * 铁律：
 * - 所有「Member + RosterEntry」写入都在**一个事务**内，失败整体回滚，不留半份数据（PRD 8.2）；
 * - 花名册 ≤ 50 人（PRD 4.2.6）：写库前用「当前在册数 + 净增」二次校验，超限抛
 *   [RosterLimitExceededException] 且不产生任何写入；
 * - `sortOrder` 用间隔 1024 分配（[RosterSortOrder]），撤销移出时**优先还原原 sortOrder**
 *   （FR-6.4 验收：职位、入册时间、排序位置全部与移出前一致）；
 * - 离队只删 `RosterEntry`，**绝不删 Member**（PRD 4.8 / FR-6.8）；
 * - 写前不自动备份：危险操作的「自动备份 + 二次确认」由 use case / UI 层负责（保持仓储单责）。
 */
@Singleton
class RosterCommandRepositoryImpl @Inject constructor(
    private val database: WarToolDatabase,
    private val memberDao: MemberDao,
    private val rosterDao: RosterDao,
) : RosterCommandRepository {

    override suspend fun addMembers(plan: RosterAddPlan, now: Long): RosterAddResult =
        database.withTransaction {
            require(now > 0L) { "now 必须是正数毫秒时间戳：$now" }
            val currentCount = rosterDao.countAll()
            ensureWithinLimit(currentCount, plan.netNewCount)

            var maxSortOrder = rosterDao.maxSortOrder()
            var addedCount = 0
            var createdMemberCount = 0

            plan.targets.forEach { target ->
                val memberId = resolveAddTarget(target, now)
                if (target.existingMemberId == null) {
                    createdMemberCount++
                }
                // 已在册则跳过（不重复添加、不重新分配 sortOrder）。
                if (rosterDao.getEntry(memberId) != null) return@forEach
                val sortOrder = RosterSortOrder.next(maxSortOrder)
                rosterDao.insert(
                    RosterEntryEntity(
                        memberId = memberId,
                        role = Role.MEMBER.wireValue,
                        joinedAt = now,
                        sortOrder = sortOrder,
                    ),
                )
                maxSortOrder = sortOrder
                addedCount++
            }

            RosterAddResult(addedCount = addedCount, createdMemberCount = createdMemberCount)
        }

    override suspend fun updateRole(memberId: Long, role: Role) {
        database.withTransaction {
            val entry = rosterDao.getEntry(memberId)
                ?: throw NoSuchElementException("该成员不在花名册中：memberId=$memberId")
            rosterDao.update(entry.copy(role = role.wireValue))
        }
    }

    override suspend fun removeMember(memberId: Long): RosterRemovedSnapshot = database.withTransaction {
        val entry = rosterDao.getEntry(memberId)
            ?: throw NoSuchElementException("该成员不在花名册中：memberId=$memberId")
        val member = memberDao.getById(memberId)
            ?: throw NoSuchElementException("成员身份不存在：memberId=$memberId")
        rosterDao.deleteEntry(memberId)
        RosterRemovedSnapshot(
            memberId = memberId,
            memberName = member.canonicalName,
            role = requireRole(entry.role),
            joinedAt = entry.joinedAt,
            sortOrder = entry.sortOrder,
        )
    }

    override suspend fun restoreMember(snapshot: RosterRemovedSnapshot): RosterRestoreResult =
        database.withTransaction {
            memberDao.getById(snapshot.memberId)
                ?: throw NoSuchElementException("成员身份不存在，无法撤销移出：memberId=${snapshot.memberId}")
            check(rosterDao.getEntry(snapshot.memberId) == null) {
                "该成员已在花名册中，不能重复撤销：memberId=${snapshot.memberId}"
            }

            val usedSortOrders = rosterDao.getAllOrdered().mapTo(HashSet()) { it.sortOrder }
            // PRD FR-6.4：必须还原原 sortOrder；只有被占用时才退让到最近可用位置。
            val sortOrderAdjusted = snapshot.sortOrder in usedSortOrders
            val sortOrder = if (sortOrderAdjusted) {
                nearestFreeSortOrder(usedSortOrders, snapshot.sortOrder)
            } else {
                snapshot.sortOrder
            }

            rosterDao.insert(
                RosterEntryEntity(
                    memberId = snapshot.memberId,
                    role = snapshot.role.wireValue,
                    joinedAt = snapshot.joinedAt,
                    sortOrder = sortOrder,
                ),
            )
            RosterRestoreResult(
                entry = RosterEntry(
                    memberId = snapshot.memberId,
                    role = snapshot.role,
                    joinedAt = snapshot.joinedAt,
                    sortOrder = sortOrder,
                ),
                sortOrderAdjusted = sortOrderAdjusted,
            )
        }

    override suspend fun replaceRoster(plan: RosterReplacePlan, now: Long): RosterReplaceResult =
        database.withTransaction {
            require(now > 0L) { "now 必须是正数毫秒时间戳：$now" }
            // PRD FR-6.8：空名单不执行（防误清空）。
            require(plan.totalAfter > 0) { "空白名单不执行（PRD FR-6.8 防误清空）" }
            val currentCount = rosterDao.countAll()
            if (plan.totalAfter > ROSTER_LIMIT) {
                // requestedCount 用「净增」口径，异常文案 = current + net = 替换后的总人数。
                throw RosterLimitExceededException(
                    ROSTER_LIMIT,
                    currentCount,
                    plan.totalAfter - currentCount,
                )
            }

            // 1) 移出：只删在册记录，Member 永久保留（PRD 4.8）。
            var removedCount = 0
            plan.toRemove.forEach { rosterMember ->
                removedCount += rosterDao.deleteEntry(rosterMember.member.id)
            }

            // 2) 职位变更：只改 RosterEntry.role（FR-6.3）。
            var roleChangedCount = 0
            plan.roleChanges.forEach { change ->
                val entry = rosterDao.getEntry(change.member.id) ?: return@forEach
                rosterDao.update(entry.copy(role = change.to.wireValue))
                roleChangedCount++
            }

            // 3) 新增：先按 canonicalName 复用身份，找不到才新建；sortOrder 在剩余最大之后顺序分配。
            var maxSortOrder = rosterDao.maxSortOrder()
            var addedCount = 0
            var createdMemberCount = 0
            plan.toAdd.forEach { entry ->
                val memberId = memberDao.findByCanonicalName(entry.name)?.id
                    ?: createMember(entry.name, now).also { createdMemberCount++ }
                if (rosterDao.getEntry(memberId) != null) return@forEach
                val sortOrder = RosterSortOrder.next(maxSortOrder)
                rosterDao.insert(
                    RosterEntryEntity(
                        memberId = memberId,
                        role = entry.role.wireValue,
                        joinedAt = now,
                        sortOrder = sortOrder,
                    ),
                )
                maxSortOrder = sortOrder
                addedCount++
            }

            RosterReplaceResult(
                addedCount = addedCount,
                removedCount = removedCount,
                roleChangedCount = roleChangedCount,
                createdMemberCount = createdMemberCount,
            )
        }

    /** 复用手动加人的一个目标：`existingMemberId` 必须存在；否则按名字新建身份。 */
    private suspend fun resolveAddTarget(target: RosterAddTarget, now: Long): Long =
        target.existingMemberId?.let { memberId ->
            memberDao.getById(memberId)?.id
                ?: throw NoSuchElementException("要复用的成员身份不存在：memberId=$memberId")
        } ?: createMember(target.name, now)

    private suspend fun createMember(canonicalName: String, now: Long): Long =
        try {
            memberDao.insert(
                MemberEntity(
                    key = UUID.randomUUID().toString(),
                    canonicalName = canonicalName,
                    createdAt = now,
                ),
            )
        } catch (exception: SQLiteConstraintException) {
            throw IllegalStateException(
                "成员名「$canonicalName」已被其他身份占用，无法新建（PRD 4.2.2 canonicalName 全局唯一）",
                exception,
            )
        }

    /** PRD 4.2.6 / FR-6.2 / 6.8：花名册最多 50 人；超限时不写库并给出具体数字。 */
    private fun ensureWithinLimit(currentCount: Int, netNewCount: Int) {
        if (currentCount + netNewCount > ROSTER_LIMIT) {
            throw RosterLimitExceededException(ROSTER_LIMIT, currentCount, netNewCount)
        }
    }

    /**
     * PRD FR-6.4「原排序已被占用 ⇒ 最近可用位置」的明确规则：
     * 先向**后**（比原 sortOrder 大）找第一个空位，找不到再向**前**找；两者都没有则抛错。
     * 这样可以保持「撤销后尽量回到原来的位置」，且结果确定可测试。
     */
    private fun nearestFreeSortOrder(usedSortOrders: Set<Int>, originalSortOrder: Int): Int {
        var after = originalSortOrder.toLong() + 1
        while (after <= Int.MAX_VALUE) {
            if (after.toInt() !in usedSortOrders) return after.toInt()
            after++
        }
        var before = originalSortOrder.toLong() - 1
        while (before >= 0) {
            if (before.toInt() !in usedSortOrders) return before.toInt()
            before--
        }
        throw IllegalStateException("花名册排序空间已满，无法还原排序位置（sortOrder=$originalSortOrder）")
    }

    private fun requireRole(wire: String): Role = requireNotNull(Role.fromWire(wire)) {
        "在册职位出现非法取值：$wire（PRD 4.2.5）"
    }

    private companion object {
        /** PRD 4.2.6 / FR-6.1：花名册上限 50 人。 */
        const val ROSTER_LIMIT: Int = 50
    }
}
