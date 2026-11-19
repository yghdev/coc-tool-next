package com.cocwar.next.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.core.datastore.BackupStateRepository
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.ThemeMode
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * 设置页 ViewModel：主题三选一并持久化到 DataStore。
 *
 * 主题偏好是 UI 偏好、不进备份（PRD 7.8）；本类只依赖 [SettingsDataStore]，不碰 Room。
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    backupStateRepository: BackupStateRepository,
) : ViewModel() {

    val themeMode: StateFlow<ThemeMode> = settingsDataStore.themeMode.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ThemeMode.SYSTEM,
    )

    /** 最近一次备份时间（epoch ms）；null = 从未备份。备份记录是 UI 偏好，不进备份 ZIP。 */
    val lastExportAt: StateFlow<Long?> = backupStateRepository.state
        .map { it.lastExportAt }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            settingsDataStore.setThemeMode(mode)
        }
    }

    private companion object {
        /** 旋转屏幕等短暂离开时保持订阅，避免主题跳回默认值。 */
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
