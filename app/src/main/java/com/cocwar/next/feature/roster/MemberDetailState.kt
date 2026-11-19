package com.cocwar.next.feature.roster

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.YearMonth
import com.cocwar.next.domain.rule.stats.MemberEventBreakdown
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats

/**
 * 成员详情页状态（PRD FR-6.5 / UI-DESIGN-SPEC §7.5）。
 *
 * 从弹层升为二级页后页面多了三件事，因此状态单独一棵树：
 * 1. 月度表现与逐场记录（跨部落战 / 联赛两个类型）；
 * 2. 月份可前后浏览（历史连续性，不必为每个历史月份单独造查询）；
 * 3. 页面内自带改职位 / 移出（左滑之外的可见入口，FR-6.4 红线）。
 */
sealed interface MemberDetailUiState {

    data object Loading : MemberDetailUiState

    data object Failed : MemberDetailUiState

    data class Content(
        val member: Member,
        /** 当前职位；已离队（无在册记录）且历史也没有职位快照时为 null。 */
        val role: Role?,
        val inRoster: Boolean,
        val joinedAt: RosterJoinedAtDisplay,
        /** 历史累计参战场次（全部月份）。 */
        val totalWarCount: Int,
        /** 待确认身份的参战记录条数（PRD FR-1.10）。 */
        val pendingCount: Int,
        val month: YearMonth,
        val monthView: MemberMonthView,
        val canGoNextMonth: Boolean = false,
        val rolePicker: RosterRolePickerState? = null,
        val removeConfirm: RosterRemoveConfirmState? = null,
        val snackbar: RosterSnackbar? = null,
    ) : MemberDetailUiState
}

/** 一次性弹层 / 提示（与数据流分开，数据刷新时不打断弹层）。 */
internal data class MemberDetailTransient(
    val rolePicker: RosterRolePickerState? = null,
    val removeConfirm: RosterRemoveConfirmState? = null,
    val snackbar: RosterSnackbar? = null,
)

/**
 * 入册时间展示口径（FR-6.5）：
 * - Recorded：花名册记录里有 joinedAt；
 * - DerivedFromFirstWar：只有首次参战时间，必须明确标注是推导值；
 * - None：两者都没有。
 */
sealed interface RosterJoinedAtDisplay {
    data class Recorded(val epochMillis: Long) : RosterJoinedAtDisplay

    data class DerivedFromFirstWar(val epochMillis: Long) : RosterJoinedAtDisplay

    data object None : RosterJoinedAtDisplay
}

/** 成员某个月的表现（两个类型各自一行 + 逐场记录）。 */
data class MemberMonthView(
    val rows: List<MemberMonthRow> = emptyList(),
    val breakdown: List<MemberMonthEvent> = emptyList(),
) {

    /** 当月任一类型有战报就算有数据（该成员没参战也要显示「未参战」而不是整块空态）。 */
    val hasEvents: Boolean get() = rows.isNotEmpty()
}

/** 某类型下的月度数据：[stats] 是 domain 算好的原值，[totalEvents] 是该类型当月总场次。 */
data class MemberMonthRow(
    val type: WarType,
    val stats: MemberMonthlyStats,
    val totalEvents: Int,
)

/** 一条逐场记录（带类型标签）；按 createdAt 倒序（最近的在前）。 */
data class MemberMonthEvent(
    val type: WarType,
    val breakdown: MemberEventBreakdown,
)

/**
 * 把「部落战 + 联赛」两份月度行收敛成成员视角。
 *
 * 纯函数，只做两件事：保留非空行、把逐场记录按时间倒序合并。
 * **不重算任何口径**——参战/出刀/星数/三星率全部是 domain 计算器给的值；
 * 行存在口径（在册补零行 / 离队无行）由仓储层的 domain 计算器实时决定，这里只收行。
 */
internal fun memberMonthView(
    war: MemberMonthRow?,
    league: MemberMonthRow?,
): MemberMonthView {
    val rows = listOfNotNull(war, league)
    val breakdown = rows
        .flatMap { row -> row.stats.eventBreakdown.map { MemberMonthEvent(row.type, it) } }
        .sortedByDescending { it.breakdown.createdAt }
    return MemberMonthView(rows = rows, breakdown = breakdown)
}

/** 月份前后翻页（东八区自然月，不读设备时区）。 */
internal fun YearMonth.previousMonth(): YearMonth =
    if (month == 1) YearMonth(year - 1, 12) else YearMonth(year, month - 1)

internal fun YearMonth.nextMonth(): YearMonth =
    if (month == 12) YearMonth(year + 1, 1) else YearMonth(year, month + 1)

/** 月份先后比较（用于「下个月」按钮的可用性）。 */
internal fun YearMonth.isAfter(other: YearMonth): Boolean =
    year * 12 + month > other.year * 12 + other.month
