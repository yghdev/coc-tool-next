package com.cocwar.next.feature.stats

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 内存版筛选存储（测试用）。
 *
 * 为什么不用真实 DataStore：DataStore 的写入走自己的 IO scope，和 `runTest` 的虚拟时钟
 * 是两套时间；全量运行时真实线程偶尔慢一步，测试就偶发失败（本模块曾约 1/5 概率红）。
 * 用内存实现后，筛选读写完全同步在测试的调度器上，不再有竞态。
 */
internal class FakeStatsFilterGateway(
    initial: StatsFilter = STATS_DEFAULT_FILTER,
) : StatsFilterGateway {

    private val state = MutableStateFlow(initial)

    /** 记录写入次数，便于断言「切类型/月份会持久化」。 */
    var updateCount: Int = 0
        private set

    override fun defaultFilter(): StatsFilter = STATS_DEFAULT_FILTER

    override fun observeFilter(): Flow<StatsFilter> = state

    override suspend fun updateFilter(filter: StatsFilter) {
        updateCount++
        state.value = filter
    }

    /** 当前值，供断言直接读取。 */
    fun current(): StatsFilter = state.value
}

/** 与 `STATS_FIXED_NOW` 对应的默认筛选（部落战 + 2026-11）。 */
internal val STATS_DEFAULT_FILTER = StatsFilter(type = com.cocwar.next.domain.model.WarType.WAR, year = 2026, month = 11)
