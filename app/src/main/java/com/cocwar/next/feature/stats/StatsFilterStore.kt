package com.cocwar.next.feature.stats

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.scope.MonthWindow
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 统计页筛选条件（PRD FR-4.1）：类型 + 任意年月。
 *
 * 月份可以是没有数据的月份，且**不自动回落**；类型默认部落战。
 */
data class StatsFilter(
    val type: WarType = WarType.WAR,
    val year: Int,
    val month: Int,
) {
    init {
        require(month in 1..12) { "统计筛选月份必须在 1..12：$month" }
    }
}

/**
 * 统计页筛选的持久化（PRD FR-4.1「筛选状态持久化」）。
 *
 * 键与战报列表筛选（`list_filter_*`）**完全隔离**：两个页面的筛选互不影响。
 * 默认值：部落战 + 当前东八区自然月；重启后恢复上次选择。
 *
 * 把 DataStore 读写收在这一个类里，ViewModel 不直接操作 preferences，
 * 也便于用临时文件 DataStore 做 JVM 单测。
 */
/**
 * 统计筛选的读写契约。
 *
 * 抽出接口是为了让 ViewModel 依赖抽象：测试用内存实现即可，
 * 不必再在 JVM 测试里启动真实 DataStore（真实 IO 线程 + 虚拟时钟 = 竞态，
 * 曾导致本模块测试在全量运行时偶发失败）。
 */
interface StatsFilterGateway {
    fun defaultFilter(): StatsFilter
    fun observeFilter(): Flow<StatsFilter>
    suspend fun updateFilter(filter: StatsFilter)
}

@Singleton
class StatsFilterStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : StatsFilterGateway {

    /**
     * 当前时间来源（epoch millis）。默认系统时钟；测试注入固定时钟后
     * 「默认当前东八区年月」可复现（PRD 6.10 不读设备时区）。
     */
    private var nowMillis: () -> Long = System::currentTimeMillis

    internal constructor(
        dataStore: DataStore<Preferences>,
        nowMillis: () -> Long,
    ) : this(dataStore) {
        this.nowMillis = nowMillis
    }

    /** 未设置过筛选键时的默认值：部落战 + 当前东八区自然月。 */
    override fun defaultFilter(): StatsFilter {
        val currentMonth = MonthWindow.yearMonthOf(nowMillis())
        return StatsFilter(
            type = WarType.WAR,
            year = currentMonth.year,
            month = currentMonth.month,
        )
    }

    /** 筛选流；未设置/存储值损坏时回落到默认值。 */
    override fun observeFilter(): Flow<StatsFilter> = dataStore.data
        .map { preferences ->
            val default = defaultFilter()
            val type = preferences[FilterTypeKey]?.let(WarType::fromWire) ?: WarType.WAR
            val year = preferences[FilterYearKey] ?: default.year
            val month = preferences[FilterMonthKey]?.takeIf { it in 1..12 } ?: default.month
            StatsFilter(type = type, year = year, month = month)
        }
        .distinctUntilChanged()

    /** 持久化筛选；返回即代表写入完成。 */
    override suspend fun updateFilter(filter: StatsFilter) {
        dataStore.edit { preferences ->
            preferences[FilterTypeKey] = filter.type.wireValue
            preferences[FilterYearKey] = filter.year
            preferences[FilterMonthKey] = filter.month
        }
    }

    internal companion object {
        /** 持久化键（契约）：与列表页 `list_filter_*` 隔离。 */
        val FilterTypeKey = stringPreferencesKey("stats_filter_type")
        val FilterYearKey = intPreferencesKey("stats_filter_year")
        val FilterMonthKey = intPreferencesKey("stats_filter_month")
    }
}
