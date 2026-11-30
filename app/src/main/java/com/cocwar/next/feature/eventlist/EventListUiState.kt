package com.cocwar.next.feature.eventlist

import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarType

/**
 * 战报列表的筛选条件（PRD FR-2.2）。
 *
 * - [type]：部落战 / 联赛互斥，默认部落战；
 * - [year] / [month]：**任意年月都可选，含没有任何数据的月份**；默认当前东八区自然月，
 *   且选中空月份后**不自动回落到有数据的月份**（PRD 6.10）。
 *
 * 该对象同时是持久化契约的载体：三个字段分别写入 DataStore 的 `list_filter_*` 键，
 * 重启后原样恢复。
 */
data class EventListFilter(
    val type: WarType = WarType.WAR,
    val year: Int,
    val month: Int,
) {
    init {
        require(month in 1..12) { "筛选月份必须在 1..12：$month" }
    }
}

/**
 * 列表中的一行：战报本体 + 成员数。
 *
 * [memberCount] 来自删除撤销快照同一条读取路径（`getEventDetail`）；读取不到时为 null，
 * 界面显示「—」而不是伪造成 0。
 */
data class EventListItem(
    val event: WarEvent,
    val memberCount: Int?,
)

/**
 * 联赛按月分组头：`YYYY年M月 · 联赛（已录 N / 7 场）`（PRD FR-2.1 / 4.3.1）。
 *
 * 本阶段（M1）组头**不可点击**；赛季视图是 M2 的范围。
 */
data class EventListLeagueGroup(
    val year: Int,
    val month: Int,
    val recordedCount: Int,
) {
    init {
        require(month in 1..12) { "分组月份必须在 1..12：$month" }
        // 正常数据由导入事务保证 ≤ 7（PRD 4.3.1）；这里只拒绝负数，异常数据也不让界面崩溃。
        require(recordedCount >= 0) { "联赛已录场次不能为负：$recordedCount" }
    }

    companion object {
        /** 一次联赛 = 7 场（PRD 4.3.1）。 */
        const val MAX_ROUNDS: Int = 7
    }
}

/**
 * 三类空态（PRD FR-2.2 / FR-4.5）。空月份不是错误：这里没有任何「加载失败」分支。
 */
sealed interface EventListEmptyState {

    /** 全库一条战报都没有：引导「去导入」。 */
    data object NoEventsAnywhere : EventListEmptyState

    /** 全库有数据，但所选月份没有任何类型的战报：引导「切换月份」+「去导入」。 */
    data class NoEventsInMonth(val year: Int, val month: Int) : EventListEmptyState

    /** 所选月份有数据，但当前类型没有：引导切换到另一种类型。 */
    data class NoEventsOfType(val type: WarType) : EventListEmptyState
}

/**
 * 一次性提示（Snackbar）：删除成功可撤销，失败只提示。
 *
 * 文案类型放在状态里而不是直接放字符串：ViewModel 保持纯 Kotlin，界面用 `stringResource` 渲染，
 * 这样文案仍全部收在 `strings_eventlist.xml`（且 JVM 单测无需 Android 资源）。
 */
sealed interface EventListUserMessage {

    /** 删除成功；5 秒内可撤销（PRD FR-2.3）。 */
    data class Deleted(val eventName: String) : EventListUserMessage

    data object DeleteFailed : EventListUserMessage

    data object RestoreFailed : EventListUserMessage
}

/**
 * 战报列表页状态。
 *
 * @property filter 当前筛选（类型 + 任意年月）；空态下也保留，月份选择器不回退。
 * @property isLoading 首次读取库内数据；不是错误态。
 * @property items 当前类型 + 当前月份的列表，按 `createdAt` 倒序（PRD FR-2.1）。
 * @property leagueGroup 仅联赛类型且当月有数据时非空。
 * @property emptyState 三类空态之一；非空时 [items] 必为空。
 * @property pendingDelete 等待确认删除的行。
 * @property userMessage 一次性 Snackbar 提示。
 * @property errorMessage 读取失败原因；非空时显示错误态与重试。
 */
data class EventListUiState(
    val filter: EventListFilter,
    val isLoading: Boolean = true,
    val items: List<EventListItem> = emptyList(),
    val leagueGroup: EventListLeagueGroup? = null,

    /**
     * 当月联赛已录场次（与筛选类型无关）：列表顶部「本月赛季」行的数据来源。
     *
     * 与 [leagueGroup] 的区别：分组头只在「联赛视图」出现，本字段任何视图都反映当月联赛进度。
     */
    val monthLeagueCount: Int = 0,
    val emptyState: EventListEmptyState? = null,
    val pendingDelete: EventListItem? = null,
    val userMessage: EventListUserMessage? = null,

    /**
     * 读取库内数据失败的原因；非空时界面显示错误态与重试。
     *
     * 与 [emptyState] 严格区分：空态是「确实没有数据」，错误态是「读不出来」。
     * 缺失这一分支会让 Room 读异常把页面永久卡在加载态。
     */
    val errorMessage: String? = null,
)
