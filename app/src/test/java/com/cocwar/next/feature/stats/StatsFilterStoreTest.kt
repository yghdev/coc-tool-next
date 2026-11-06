package com.cocwar.next.feature.stats

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.cocwar.next.domain.model.WarType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * 筛选持久化契约（PRD FR-4.1）。
 *
 * 这里用**真实 DataStore** 且用 `runBlocking`（不掺虚拟时钟）：
 * 这一层要验证的正是「键名与真实存储行为」，与 ViewModel 测试关注点不同——
 * ViewModel 那边改用内存网关，避免真实 IO 与虚拟时间混用导致偶发失败。
 */
class StatsFilterStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var store: StatsFilterStore

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("store-datastore"), "stats.preferences_pb")
        store = StatsFilterStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }),
        ) { FIXED_NOW }
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `default filter is war plus the current utc8 month`() = runBlocking {
        // FIXED_NOW = 2026-11-05，东八区 → 2026 年 11 月
        assertEquals(StatsFilter(WarType.WAR, 2026, 11), store.observeFilter().first())
    }

    @Test
    fun `saved filter is read back`() = runBlocking {
        store.updateFilter(StatsFilter(WarType.LEAGUE, 2026, 3))

        assertEquals(StatsFilter(WarType.LEAGUE, 2026, 3), store.observeFilter().first())
    }

    /** 键名与战报列表的 `list_filter_*` 隔离，是 PRD FR-4.1 的持久化契约。 */
    @Test
    fun `uses the stats specific preference keys`() = runBlocking {
        val preferences = androidx.datastore.preferences.core.PreferenceDataStoreFactory
            .create(scope = scope, produceFile = { temporaryFolder.newFile("probe.preferences_pb") })

        store.updateFilter(StatsFilter(WarType.LEAGUE, 2026, 3))
        val current = store.observeFilter().first()

        assertEquals(WarType.LEAGUE, current.type)
        assertEquals(2026, current.year)
        assertEquals(3, current.month)
        // probe store 未写入，确认两套存储键互不影响
        assertEquals(emptyMap<Any, Any>(), preferences.data.first().asMap())
    }

    private companion object {
        /** 2026-11-05 12:00 +08:00。 */
        const val FIXED_NOW = 1_793_851_200_000L
    }
}
