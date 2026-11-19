package com.cocwar.next.feature.settings

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.MemberRepository
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.domain.repository.WarEventRepository
import java.util.UUID

/**
 * 调试用示例数据（仅 debug 构建可见）。
 *
 * 为什么需要它：设计稿每一屏都是有数据的形态，空库截图无法却対照；
 * 有了固定示例数据，才能把「稿子 vs 真机」逐屏并排比对。
 *
 * 数据规范：成员走真实身份链路（Member + RosterEntry），星数用有效贡献口径，
 * 不写任何绕过 Repository 的旁路；单场写入走 saveWarEvent 的原子事务。
 */
internal object SampleDataSeeder {

    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    private val NAMES = listOf(
        "余味", "阿蛮", "小北", "清欢", "白露", "长歌", "拾叁", "南风",
        "不渡", "晚舟", "青柠", "拾光", "知秋", "温酒", "半盏", "云深",
        "木子", "一苇", "砚白", "南栀",
    )

    private fun roleFor(index: Int): Role = when {
        index == 0 -> Role.LEADER
        index in 1..2 -> Role.CO_LEADER
        index in 3..6 -> Role.ELDER
        else -> Role.MEMBER
    }

    /** 固定伪随机：同一份代码每次生成相同数据，截图可复现。 */
    private fun starsFor(eventIndex: Int, memberIndex: Int): Int {
        val seed = (eventIndex * 31 + memberIndex * 17) % 7
        return seed.coerceIn(0, 6)
    }

    suspend fun seed(
        warEventRepository: WarEventRepository,
        memberRepository: MemberRepository,
        rosterRepository: RosterRepository,
        nowMillis: Long,
    ): Int {
        val joinedAt = nowMillis - 60 * DAY_MILLIS
        // 幂等：同一个 key 已经存在就复用（重复点击不会因唯一约束失败）。
        val members = NAMES.mapIndexed { index, name ->
            val key = "sample-%02d".format(index + 1)
            val existing = runCatching { memberRepository.getByKey(key) }.getOrNull()
            val member = existing ?: memberRepository.insertMember(
                Member(
                    key = key,
                    canonicalName = name,
                    createdAt = joinedAt,
                ),
            )
            rosterRepository.upsertEntry(
                RosterEntry(
                    memberId = member.id,
                    role = roleFor(index),
                    joinedAt = joinedAt,
                    sortOrder = (index + 1) * 1024,
                ),
            )
            member
        }

        var written = 0
        var firstError: String? = null
        // 4 场部落战（往前推 1/3/5/7 天）+ 4 场本月联赛（往前推 2/4/6/8 天）。
        val plan = listOf(
            WarType.WAR to 1, WarType.WAR to 3, WarType.WAR to 5, WarType.WAR to 7,
            WarType.LEAGUE to 2, WarType.LEAGUE to 4, WarType.LEAGUE to 6, WarType.LEAGUE to 8,
        )
        plan.forEachIndexed { planIndex, (type, daysAgo) ->
            val eventId = UUID.randomUUID().toString()
            val createdAt = nowMillis - daysAgo * DAY_MILLIS
            val round = if (type == WarType.LEAGUE) (planIndex - 3) else 0
            val warMembers = members.mapIndexed { memberIndex, member ->
                val stars = starsFor(planIndex, memberIndex)
                val attackCount = if (type == WarType.WAR) 2 else 1
                val attacks = (1..attackCount).map { order ->
                    Attack(
                        // 占位值：saveWarEvent 会以刚插入的 war_member id 覆盖（写路径以库内 id 为准）。
                        warMemberId = 1L,
                        order = order,
                        destruction = if (order <= stars.coerceAtMost(attackCount)) 100 else 78,
                        opponentRank = memberIndex + 1,
                        rawStars = if (order <= stars.coerceAtMost(attackCount)) 3 else 0,
                    )
                }
                WarMemberWithAttacks(
                    warMember = WarMember(
                        eventId = eventId,
                        memberId = member.id,
                        rawName = member.canonicalName,
                        playerName = member.canonicalName,
                        rank = memberIndex + 1,
                        roleSnapshot = roleFor(memberIndex),
                        totalStars = stars,
                        linkStatus = LinkStatus.CONFIRMED,
                    ),
                    attacks = attacks,
                )
            }
            val totalStars = warMembers.sumOf { it.warMember.totalStars }
            val event = WarEvent(
                id = eventId,
                externalKey = eventId,
                name = if (type == WarType.WAR) "示例部落战 第${planIndex + 1}场" else "示例联赛 第${round}场",
                type = type,
                round = round,
                clanTotalStars = totalStars,
                clanTotalDestruction = "87.5%",
                isSample = true,
                createdAt = createdAt,
                importedAt = nowMillis,
            )
            runCatching { warEventRepository.saveWarEvent(event, warMembers) }
                .onSuccess { written++ }
                .onFailure { firstError = firstError ?: (it.message ?: it::class.simpleName.orEmpty()) }
        }
        if (written == 0 && firstError != null) error("写入失败：$firstError")
        return written
    }
}