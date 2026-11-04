package com.cocwar.next.domain.rule.stats.fixtures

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
import com.cocwar.next.domain.rule.scope.MonthWindow

/**
 * PRD 11.3 的 20 场自建 fixture（人工构造，不来自任何历史实现）。
 *
 * 规模：12 场部落战 + 8 场联赛，跨 2026 年 9/10/11 三个月；40 名成员身份，其中 35 名在册。
 * 覆盖边界：空刀占位（destruction = 0）、满摧毁（100）、缺失对手序号（opponentRank = null）、
 * 同名成员（两人 rawName 都是「余味」）、补刀（多人打同一 opponentRank，ΣrawStars ≠ ΣtotalStars）、
 * 联赛单刀（每人只 1 个进攻槽位）、rank 正常 1..N、赛季缺阵（10 月第 3 场少 1 人）。
 *
 * **期望值一律由测试里的手算常量给出**，本文件只负责造数据，不计算任何统计口径。
 *
 * 数据形态（每月相同模式，便于手算）：
 * - 部落战 30 人：rank 1..10 每刀 100 拿 3 星；rank 11..20 两刀各 60 拿 2 星（补刀）；
 *   rank 21..25 两刀皆空（0 星）；rank 26..30 一刀 50 拿 1 星、另一刀空。
 *   ⇒ 单场：使用进攻 35 / 理论槽位 60 / 三星 10 / 星数 55 / 场均摧毁率 70.0。
 * - 联赛 25 人：rank 1..10 一刀 100 拿 3 星；rank 11..20 一刀 40 拿 1 星；rank 21..25 空刀。
 *   ⇒ 单场：使用进攻 20 / 理论槽位 25 / 三星 10 / 星数 40 / 场均摧毁率 70.0。
 *   11 月第 7 场为「满场」：25 人各一刀 100 ⇒ 星数 75 = 理论最大 75。
 */
object StatsFixture20 {

    const val YEAR: Int = 2026
    val MONTHS: List<Int> = listOf(9, 10, 11)

    const val MEMBER_COUNT: Int = 40
    const val ROSTER_COUNT: Int = 35
    const val WAR_EVENT_COUNT: Int = 12
    const val LEAGUE_EVENT_COUNT: Int = 8

    val WAR_COUNT_BY_MONTH: Map<Int, Int> = mapOf(9 to 3, 10 to 4, 11 to 5)
    val LEAGUE_COUNT_BY_MONTH: Map<Int, Int> = mapOf(9 to 2, 10 to 3, 11 to 3)

    // 单场手算常量（部落战 / 常规联赛）。
    const val WAR_MEMBER_COUNT: Int = 30
    const val WAR_TOTAL_STARS: Int = 55
    const val WAR_USED_ATTACKS: Int = 35
    const val WAR_THREE_STARS: Int = 10
    const val WAR_THEORETICAL_SLOTS: Int = 60
    const val WAR_AVERAGE_DESTRUCTION: Double = 70.0

    const val LEAGUE_MEMBER_COUNT: Int = 25
    const val LEAGUE_TOTAL_STARS: Int = 40
    const val LEAGUE_USED_ATTACKS: Int = 20
    const val LEAGUE_THREE_STARS: Int = 10
    const val LEAGUE_THEORETICAL_SLOTS: Int = 25
    const val LEAGUE_AVERAGE_DESTRUCTION: Double = 70.0

    /** 满场联赛（11 月第 7 场）的手算常量。 */
    const val FULL_LEAGUE_TOTAL_STARS: Int = 75
    const val FULL_LEAGUE_USED_ATTACKS: Int = 25
    const val FULL_LEAGUE_THREE_STARS: Int = 25

    private const val DAY_MILLIS: Long = 86_400_000L
    private val BASE_TIME: Long = dayStart(9, 1)

    private val WAR_DAYS_BY_MONTH: Map<Int, List<Int>> = mapOf(
        9 to listOf(5, 12, 19),
        10 to listOf(3, 10, 17, 24),
        11 to listOf(1, 8, 15, 22, 29),
    )

    /** 联赛：月 → (第 N 场 to 日)。故意让 10/11 月缺场次（round 不连续）。 */
    private val LEAGUE_ROUNDS_BY_MONTH: Map<Int, List<Pair<Int, Int>>> = mapOf(
        9 to listOf(1 to 24, 2 to 26),
        10 to listOf(1 to 25, 3 to 26, 6 to 27),
        11 to listOf(1 to 25, 2 to 26, 7 to 27),
    )

    private const val PENDING_WAR_EVENT_ID: String = "war-2026-09-02"

    private fun dayStart(month: Int, day: Int): Long =
        MonthWindow.startInclusiveMillis(YEAR, month) + (day - 1) * DAY_MILLIS

    private fun pad2(value: Int): String = value.toString().padStart(2, '0')

    private fun canonicalName(memberId: Long): String = when (memberId) {
        36L -> "余味1"
        37L -> "余味2"
        else -> "成员" + pad2(memberId.toInt())
    }

    /** 40 名成员身份；36/37 两人原始名都是「余味」，展示名用编号区分（PRD 4.6.1）。 */
    val members: List<Member> = (1L..MEMBER_COUNT.toLong()).map { memberId ->
        Member(
            id = memberId,
            key = "member-key-" + pad2(memberId.toInt()),
            canonicalName = canonicalName(memberId),
            createdAt = BASE_TIME + memberId,
        )
    }

    private fun roleFor(memberId: Long): Role = when (memberId) {
        1L -> Role.LEADER
        2L -> Role.CO_LEADER
        3L, 4L, 5L -> Role.ELDER
        else -> Role.MEMBER
    }

    /** 在册 35 人（1..35）；36..40 有战绩但已离队，用于验证「成员数据整行隐藏 / 赛季保留」。 */
    val roster: List<RosterMember> = members
        .filter { it.id <= ROSTER_COUNT }
        .map { member ->
            RosterMember(
                member = member,
                entry = RosterEntry(
                    memberId = member.id,
                    role = roleFor(member.id),
                    joinedAt = BASE_TIME + member.id,
                    sortOrder = (member.id * 1024L).toInt(),
                ),
            )
        }

    private data class EventMeta(
        val id: String,
        val name: String,
        val month: Int,
        val createdAt: Long,
    )

    private fun warMeta(month: Int, sequence: Int, day: Int): EventMeta = EventMeta(
        id = "war-${YEAR}-${pad2(month)}-${pad2(sequence)}",
        name = "0${pad2(YEAR % 100)}${pad2(month)}${pad2(sequence)}",
        month = month,
        createdAt = dayStart(month, day),
    )

    private fun leagueMeta(month: Int, round: Int, day: Int): EventMeta = EventMeta(
        id = "league-${YEAR}-${pad2(month)}-${pad2(round)}",
        name = "1${pad2(YEAR % 100)}${pad2(month)}${pad2(round)}",
        month = month,
        createdAt = dayStart(month, day),
    )

    val warDetailsByMonth: Map<Int, List<WarEventDetail>> =
        WAR_DAYS_BY_MONTH.mapValues { (month, days) ->
            days.mapIndexed { index, day -> buildWarDetail(warMeta(month, index + 1, day)) }
        }

    val leagueDetailsByMonth: Map<Int, List<WarEventDetail>> =
        LEAGUE_ROUNDS_BY_MONTH.mapValues { (month, rounds) ->
            rounds.map { (round, day) -> buildLeagueDetail(month, round, day) }
        }

    fun warDetails(month: Int): List<WarEventDetail> = warDetailsByMonth.getValue(month)

    fun leagueDetails(month: Int): List<WarEventDetail> = leagueDetailsByMonth.getValue(month)

    /** 某月的全部事件详情，按 createdAt 升序。 */
    fun detailsInMonth(month: Int): List<WarEventDetail> =
        (warDetails(month) + leagueDetails(month)).sortedBy { it.event.createdAt }

    val allDetails: List<WarEventDetail>
        get() = MONTHS.flatMap { detailsInMonth(it) }

    val allEvents: List<WarEvent>
        get() = allDetails.map { it.event }

    // ---------------------------------------------------------------------
    // 部落战
    // ---------------------------------------------------------------------

    private fun buildWarDetail(meta: EventMeta): WarEventDetail {
        val event = WarEvent(
            id = meta.id,
            externalKey = "external-${meta.id}",
            name = meta.name,
            type = WarType.WAR,
            round = 0,
            clanTotalStars = WAR_TOTAL_STARS,
            clanTotalDestruction = "70.0%",
            isSample = false,
            createdAt = meta.createdAt,
            importedAt = meta.createdAt,
        )
        val participants = (1..WAR_MEMBER_COUNT).map { rank ->
            val memberId = rank.toLong()
            val linkStatus = if (meta.id == PENDING_WAR_EVENT_ID && rank == WAR_MEMBER_COUNT) {
                LinkStatus.PENDING
            } else {
                LinkStatus.CONFIRMED
            }
            val warMember = WarMember(
                id = rank.toLong(),
                eventId = event.id,
                memberId = memberId,
                rawName = canonicalName(memberId),
                playerName = canonicalName(memberId),
                rank = rank,
                roleSnapshot = Role.MEMBER,
                totalStars = warTotalStars(rank),
                linkStatus = linkStatus,
            )
            WarMemberWithAttacks(warMember, warAttacks(rank, warMemberId = rank.toLong()))
        }
        return WarEventDetail(event, participants)
    }

    private fun warTotalStars(rank: Int): Int = when (rank) {
        in 1..10 -> 3
        in 11..20 -> 2
        in 21..25 -> 0
        else -> 1
    }

    /** 部落战两刀：11..20 名补刀同一目标（rawStars 合计 6，有效贡献只有 2）。 */
    private fun warAttacks(rank: Int, warMemberId: Long): List<Attack> = when (rank) {
        in 1..10 -> listOf(
            Attack(
                warMemberId = warMemberId,
                order = 1,
                destruction = 100,
                opponentRank = rank,
                rawStars = 3,
            ),
        )
        in 11..20 -> listOf(
            Attack(
                warMemberId = warMemberId,
                order = 1,
                destruction = 60,
                opponentRank = rank - 10,
                rawStars = 3,
            ),
            Attack(
                warMemberId = warMemberId,
                order = 2,
                destruction = 60,
                opponentRank = rank - 10,
                rawStars = 3,
            ),
        )
        in 21..25 -> listOf(
            Attack(warMemberId = warMemberId, order = 1, destruction = 0),
            Attack(warMemberId = warMemberId, order = 2, destruction = 0),
        )
        else -> listOf(
            // 26..30：已使用进攻但没有记录对手序号（PRD 4.2.4 允许 null）。
            Attack(
                warMemberId = warMemberId,
                order = 1,
                destruction = 50,
                opponentRank = null,
                rawStars = 1,
            ),
            Attack(warMemberId = warMemberId, order = 2, destruction = 0),
        )
    }

    // ---------------------------------------------------------------------
    // 联赛
    // ---------------------------------------------------------------------

    private fun buildLeagueDetail(month: Int, round: Int, day: Int): WarEventDetail {
        val meta = leagueMeta(month, round, day)
        val isFullRound = month == 11 && round == 7
        // 10 月第 3 场少 1 人：用于验证赛季「缺阵」= 已录场次 − 出现场次。
        val omittedMemberId: Long? = if (month == 10 && round == 3) 40L else null
        val participantMemberIds = ((1L..20L) + (36L..40L)).filter { it != omittedMemberId }

        val event = WarEvent(
            id = meta.id,
            externalKey = "external-${meta.id}",
            name = meta.name,
            type = WarType.LEAGUE,
            round = round,
            clanTotalStars = if (isFullRound) FULL_LEAGUE_TOTAL_STARS else LEAGUE_TOTAL_STARS,
            clanTotalDestruction = if (isFullRound) "100.0%" else "70.0%",
            isSample = false,
            createdAt = meta.createdAt,
            importedAt = meta.createdAt,
        )

        val participants = participantMemberIds.mapIndexed { index, memberId ->
            val rank = index + 1
            val warMember = WarMember(
                id = rank.toLong(),
                eventId = event.id,
                memberId = memberId,
                rawName = if (memberId == 36L || memberId == 37L) "余味" else canonicalName(memberId),
                playerName = canonicalName(memberId),
                rank = rank,
                // 36 号在联赛里的职位快照是「长老」，用于验证花名册为空时回退快照（PRD 4.4）。
                roleSnapshot = if (memberId == 36L) Role.ELDER else Role.MEMBER,
                totalStars = leagueTotalStars(rank, isFullRound),
                linkStatus = leagueLinkStatus(month, round, memberId),
            )
            WarMemberWithAttacks(
                warMember = warMember,
                attacks = listOf(leagueAttack(rank, isFullRound, warMemberId = rank.toLong())),
            )
        }
        return WarEventDetail(event, participants)
    }

    private fun leagueTotalStars(rank: Int, isFullRound: Boolean): Int = when {
        isFullRound -> 3
        rank <= 10 -> 3
        rank <= 20 -> 1
        else -> 0
    }

    private fun leagueAttack(rank: Int, isFullRound: Boolean, warMemberId: Long): Attack = when {
        isFullRound -> Attack(
            warMemberId = warMemberId,
            order = 1,
            destruction = 100,
            opponentRank = rank,
            rawStars = 3,
        )
        rank <= 10 -> Attack(
            warMemberId = warMemberId,
            order = 1,
            destruction = 100,
            opponentRank = rank,
            rawStars = 3,
        )
        rank <= 20 -> Attack(
            warMemberId = warMemberId,
            order = 1,
            destruction = 40,
            opponentRank = rank,
            rawStars = 1,
        )
        else -> Attack(warMemberId = warMemberId, order = 1, destruction = 0)
    }

    /** 9 月第 2 场 36/37 号、10 月第 6 场 39 号为待确认身份（FR-4.6）。 */
    private fun leagueLinkStatus(month: Int, round: Int, memberId: Long): LinkStatus = when {
        month == 9 && round == 2 && (memberId == 36L || memberId == 37L) -> LinkStatus.PENDING
        month == 10 && round == 6 && memberId == 39L -> LinkStatus.PENDING
        else -> LinkStatus.CONFIRMED
    }
}
