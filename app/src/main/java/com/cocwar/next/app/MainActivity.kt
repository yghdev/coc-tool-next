package com.cocwar.next.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.datastore.ThemeMode
import com.cocwar.next.core.ui.theme.CocWarToolTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * 唯一 Activity：只负责主题偏好接线与导航壳，不承载业务逻辑。
 *
 * 主题在 Activity 根节点解析（而不是每个屏幕各自解析），保证深浅色切换时整窗一致；
 * 主题偏好是 UI 偏好、不进备份（PRD 7.8）。
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var settingsDataStore: SettingsDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by settingsDataStore.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            CocWarToolTheme(themeMode = themeMode) {
                WarToolApp()
            }
        }
    }
}
