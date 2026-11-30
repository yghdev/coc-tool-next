package com.cocwar.next.feature.imports

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.cocwar.next.core.datastore.SettingsDataStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 从截屏完成通知进入导入页时的模式处理（PRD FR-11.7 / UI-DESIGN-SPEC 7.7.2）。
 *
 * 要求是「临时切截图模式、**不覆写**用户偏好」：偏好里存 CSV，进页面后展示 SCREENSHOT，
 * 但偏好必须还是 CSV——下次普通进入要回到用户自己的选择。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ImportForceModeTest : ImportViewModelTestBase() {

    @Test
    fun `强制截图模式后偏好仍是上一次的选择`() = runTest(mainDispatcher) {
        val store = SettingsDataStore(InMemoryPreferences())
        store.setImportMode(ImportMode.CSV.wireValue)
        val viewModel = importViewModel(store)
        advanceUntilIdle()
        assertEquals(ImportMode.CSV, viewModel.importMode.value)

        viewModel.forceImportMode(ImportMode.SCREENSHOT)
        advanceUntilIdle()

        assertEquals(ImportMode.SCREENSHOT, viewModel.importMode.value)
        assertEquals(
            "强制模式不能写偏好",
            ImportMode.CSV.wireValue,
            store.importMode.first(),
        )
    }

    @Test
    fun `偏好读取晚于强制切换时不会把模式改回去`() = runTest(mainDispatcher) {
        val store = SettingsDataStore(InMemoryPreferences())
        store.setImportMode(ImportMode.CSV.wireValue)
        val viewModel = importViewModel(store)

        // 构造时发起的「读偏好」还没被调度；通知路径先一步把模式切成截图。
        viewModel.forceImportMode(ImportMode.SCREENSHOT)
        advanceUntilIdle()

        assertEquals(ImportMode.SCREENSHOT, viewModel.importMode.value)
    }

    @Test
    fun `普通切换仍然记忆偏好`() = runTest(mainDispatcher) {
        val store = SettingsDataStore(InMemoryPreferences())
        val viewModel = importViewModel(store)

        viewModel.setImportMode(ImportMode.SCREENSHOT)
        advanceUntilIdle()

        assertEquals(ImportMode.SCREENSHOT, viewModel.importMode.value)
        assertEquals(ImportMode.SCREENSHOT.wireValue, store.importMode.first())
    }

    private fun importViewModel(store: SettingsDataStore) = ImportViewModel(
        memberRepository = FakeMemberRepository(),
        rosterRepository = FakeRosterRepository(),
        warEventRepository = FakeWarEventRepository(),
        warImportRepository = FakeWarImportRepository(),
        settingsDataStore = store,
        traceRepository = FakeRecognitionTraceRepository(),
    )
}

/** 内存版 DataStore：导入页只用到「模式」这一条偏好。 */
private class InMemoryPreferences : DataStore<Preferences> {

    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }
}
