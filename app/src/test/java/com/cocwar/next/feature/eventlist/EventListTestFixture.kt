package com.cocwar.next.feature.eventlist

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.WarEventRepository
import com.cocwar.next.domain.rule.scope.MonthWindow
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * 战报列表测试的固定 fixture 与 fake Repository。
 *
 * 期望值只来自 PRD 口径（东八区月份窗口、联赛 1~7 场）与固定数据，不来自任何历史实现。
 */

/** 东八区 2026-11-04 12:00：默认筛选因此是 2026 年 11 月。 */
internal val FIXED_NOW_MILLIS: Long = utc8Millis(2026, 11, 4)

/** 东八区时间戳（PRD 6.10：月份窗口固定 UTC+8）。 */
internal fun utc8Millis(
    year: Int,
    month: Int,
    day: Int,
    hour: Int = 12,
    minute: Int = 0,
): Long = LocalDateTime.of(LocalDate.of(year, month, day), LocalTime.of(hour, minute))
    .atOffset(ZoneOffset.ofHours(8))
    .toInstant()
    .toEpochMilli()

/** 标准名 `0261101` = 2026 年 11 月第 1 场部落战（PRD 4.3），界面显示「第 1 场」。 */
internal fun warEvent(id: String, createdAt: Long, name: String = "0261101"): WarEvent = WarEvent(
    id = id,
    externalKey = id,
    name = name,
    type = WarType.WAR,
    round = 0,
    clanTotalStars = 30,
    clanTotalDestruction = "82.0%",
    createdAt = createdAt,
    importedAt = createdAt,
)

/** 联赛第 [round] 场，标准名 `12611XX`（PRD 4.3）。 */
internal fun leagueEvent(round: Int, createdAt: Long): WarEvent = WarEvent(
    id = "league-$round",
    externalKey = "league-$round",
    name = "12611${round.toString().padStart(2, '0')}",
    type = WarType.LEAGUE,
    round = round,
    clanTotalStars = round * 3,
    clanTotalDestruction = "80.0%",
    createdAt = createdAt,
    importedAt = createdAt,
)

/** 带 [memberCount] 名参战成员的详情快照（删除撤销与成员数展示用）。 */
internal fun detailOf(event: WarEvent, memberCount: Int): WarEventDetail = WarEventDetail(
    event = event,
    members = (1..memberCount).map { rank ->
        WarMemberWithAttacks(
            warMember = WarMember(
                id = rank.toLong(),
                eventId = event.id,
                memberId = rank.toLong(),
                rawName = "成员$rank",
                playerName = "成员$rank",
                rank = rank,
                roleSnapshot = Role.MEMBER,
                totalStars = 3,
            ),
        )
    },
)

/**
 * 列表用 fake Repository：库内数据是可控的 [MutableStateFlow]，写操作只记录调用顺序，
 * 不做真实事务（事务与还原语义由 data 层测试覆盖）。
 */
internal class FakeWarEventRepository(
    events: List<WarEvent> = emptyList(),
) : WarEventRepository {

    val events = MutableStateFlow(events)
    val details = mutableMapOf<String, WarEventDetail>()
    val calls = mutableListOf<String>()
    val typeMonthQueries = mutableListOf<Triple<WarType, Int, Int>>()
    val restored = mutableListOf<WarEventDetail>()
    var restoreError: Throwable? = null

    override fun observeEvents(): Flow<List<WarEvent>> =
        events.map { list -> list.sortedByDescending(WarEvent::createdAt) }

    override fun observeEventsInMonth(year: Int, month: Int): Flow<List<WarEvent>> =
        events.map { list ->
            list.filter { event -> isInMonth(event.createdAt, year, month) }
                .sortedByDescending(WarEvent::createdAt)
        }

    override fun observeEventCount(): Flow<Int> = events.map { it.size }

    override fun observeEventDetail(eventId: String): Flow<WarEventDetail?> =
        events.map { list -> if (list.any { it.id == eventId }) details[eventId] else null }

    override fun observeEventsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEvent>> {
        typeMonthQueries += Triple(type, year, month)
        return events.map { list ->
            list.filter { event -> event.type == type && isInMonth(event.createdAt, year, month) }
                .sortedByDescending(WarEvent::createdAt)
        }
    }

    override fun observeEventDetailsByTypeAndMonth(
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<List<WarEventDetail>> = flowOf(emptyList())

    override suspend fun getByExternalKey(externalKey: String): WarEvent? =
        events.value.firstOrNull { it.externalKey == externalKey }

    override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) {
        error("列表测试不写库")
    }

    override suspend fun deleteEvent(eventId: String) {
        calls += "deleteEvent:$eventId"
        events.value = events.value.filterNot { it.id == eventId }
        details.remove(eventId)
    }

    override suspend fun getEventDetail(eventId: String): WarEventDetail? {
        calls += "getEventDetail:$eventId"
        return details[eventId]
    }

    /** 列表页成员数批量读：真实实现一次 GROUP BY，这里按 details 映射模拟。 */
    override suspend fun getMemberCounts(eventIds: List<String>): Map<String, Int> {
        calls += "getMemberCounts:${eventIds.size}"
        return eventIds.mapNotNull { id -> details[id]?.let { id to it.members.size } }.toMap()
    }

    override suspend fun restoreEvent(detail: WarEventDetail) {
        calls += "restoreEvent:${detail.event.id}"
        restoreError?.let { throw it }
        restored += detail
        details[detail.event.id] = detail
        events.value = events.value + detail.event
    }

    override suspend fun renameEvent(eventId: String, newName: String) {
        error("列表测试不改名")
    }

    override suspend fun updateEventDate(eventId: String, createdAt: Long) {
        error("列表测试不改日期")
    }

    override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) {
        error("列表测试不改进攻")
    }

    override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) {
        error("列表测试不改成员名")
    }

    override suspend fun updateWarMemberIdentity(
        warMemberId: Long,
        targetMemberId: Long,
        linkStatus: LinkStatus,
    ) {
        error("列表测试不改身份")
    }

    private fun isInMonth(epochMillis: Long, year: Int, month: Int): Boolean =
        MonthWindow.yearMonthOf(epochMillis) == MonthWindow.range(year, month).yearMonth
}
