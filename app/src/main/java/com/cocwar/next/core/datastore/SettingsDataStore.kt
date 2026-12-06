package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cocwar.next.domain.capture.ScreenshotRetention
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.repository.ScreenshotRetentionSettings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Preferences DataStore 里主题模式的键。键名属于持久化契约，改名会让已有偏好失效。 */
internal val ThemeModePreferenceKey = stringPreferencesKey("theme_mode")

/** 导入页模式（截图 / CSV）的键；v2.4 新增，属于 UI 偏好。 */
internal val ImportModePreferenceKey = stringPreferencesKey("import_mode")

/**
 * 是否已经为「去截屏」问过一次通知权限（PRD FR-11.6）。
 *
 * 问过就不再反复弹系统授权框：被拒后改走「截图工具」页的兜底卡，
 * 用户想再开可以点那里的「开启通知」。
 */
internal val CaptureNotificationPromptedKey = booleanPreferencesKey("capture_notification_prompted")

/**
 * 截图保留期（PRD FR-11.8）：已导入战报的截图批次保留多少天。
 *
 * 存的是 [ScreenshotRetention.wireValue]；未设置过或存值损坏时按默认 7 天。
 */
internal val ScreenshotRetentionKey = stringPreferencesKey("screenshot_retention")

/**
 * 在线识别 API Key 的密文键（前缀 + 引擎标识：ocr_dashscope_key）。
 *
 * 存的是 OcrKeyVault 加密后的密文，不是明文；这些键不进备份（PRD 7.8）。
 */
internal fun ocrKeyBlobKey(engine: String) = stringPreferencesKey("ocr_" + engine + "_key")

/**
 * 用户点过「跳过此版本」的 versionCode（PRD FR-13.4）。
 *
 * 存成字符串是因为 Preferences 只有 Int/Long 等基础类型，而「没跳过过」需要与
 * 「跳过 0」区分开——用 null 表示从没跳过最干净。值损坏时按「没跳过」处理。
 */
internal val UpdateSkippedVersionCodeKey = stringPreferencesKey("update_skipped_version_code")

/**
 * 用户为「检查更新」选的渠道（PRD FR-13.6）。
 *
 * 存 [UpdateChannel.wireValue]；**没有这个键 = 跟随安装包**（预览版默认收预览版更新）。
 * 用「无值」而不是「显式写 stable」来区分「跟随」与「用户真的选了稳定版」。
 */
internal val UpdateChannelKey = stringPreferencesKey("update_channel")

/**
 * UI 偏好与轻量持久状态（主题 / 导入模式 / 通知授权 / OCR Key 密文 / 更新渠道与跳过版本）的唯一读写入口。
 *
 * 为什么单独一层：这些不是业务数据，不写 Room、不进备份（PRD 7.8）；
 * 屏幕与 ViewModel 只依赖本类，不直接碰 DataStore API。
 *
 * 持久化文件由 [SettingsDataStoreModule] 提供，进程内单例（DataStore 同一文件只允许一个实例）。
 */
@Singleton
class SettingsDataStore @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ScreenshotRetentionSettings {

    /** 主题模式流；未设置过或存值损坏时发射 [ThemeMode.SYSTEM]。 */
    val themeMode: Flow<ThemeMode> = dataStore.data.map { preferences ->
        ThemeMode.fromWireValue(preferences[ThemeModePreferenceKey])
    }

    /** 持久化主题模式；返回即代表写入完成。 */
    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { preferences ->
            preferences[ThemeModePreferenceKey] = mode.wireValue
        }
    }

    /** 上次使用的导入模式（原始值）；从未设置过为 null。 */
    val importMode: Flow<String?> = dataStore.data.map { preferences ->
        preferences[ImportModePreferenceKey]
    }

    /** 记忆导入模式；返回即代表写入完成。 */
    suspend fun setImportMode(mode: String) {
        dataStore.edit { preferences ->
            preferences[ImportModePreferenceKey] = mode
        }
    }

    /** 是否已经问过通知权限；从未问过为 false（FR-11.6 只在首次点击时申请）。 */
    val captureNotificationPrompted: Flow<Boolean> = dataStore.data.map { preferences ->
        preferences[CaptureNotificationPromptedKey] ?: false
    }

    /** 记下「问过通知权限」；返回即代表写入完成。 */
    suspend fun markCaptureNotificationPrompted() {
        dataStore.edit { preferences ->
            preferences[CaptureNotificationPromptedKey] = true
        }
    }

    /** 截图保留期流；未设置过或存值损坏时发射 [ScreenshotRetention.DEFAULT]（FR-11.8）。 */
    override val screenshotRetention: Flow<ScreenshotRetention> = dataStore.data.map { preferences ->
        ScreenshotRetention.fromWireValue(preferences[ScreenshotRetentionKey])
    }

    /** 持久化截图保留期；返回即代表写入完成。 */
    override suspend fun setScreenshotRetention(retention: ScreenshotRetention) {
        dataStore.edit { preferences ->
            preferences[ScreenshotRetentionKey] = retention.wireValue
        }
    }

    /** 指定引擎的 OCR Key 密文流；未设置过为 null（密文原始值，给 KeyVault 解密用）。 */
    fun ocrKeyBlob(engine: String): Flow<String?> =
        dataStore.data.map { preferences -> preferences[ocrKeyBlobKey(engine)] }

    /** 写 / 清（null）指定引擎的 OCR Key 密文；返回即代表写入完成。 */
    suspend fun setOcrKeyBlob(engine: String, blob: String?) {
        dataStore.edit { preferences ->
            val key = ocrKeyBlobKey(engine)
            if (blob == null) preferences.remove(key) else preferences[key] = blob
        }
    }

    /** 被跳过的新版本 versionCode 流；从没跳过为 null（PRD FR-13.4）。 */
    val updateSkippedVersionCode: Flow<Int?> = dataStore.data.map { preferences ->
        preferences[UpdateSkippedVersionCodeKey]?.toIntOrNull()
    }

    /** 记住「这个版本我暂时不装」；返回即代表写入完成。 */
    suspend fun skipUpdateVersion(versionCode: Int) {
        dataStore.edit { preferences ->
            preferences[UpdateSkippedVersionCodeKey] = versionCode.toString()
        }
    }

    /** 用户选的更新渠道流；**null = 跟随安装包**（FR-13.6）。 */
    val updateChannel: Flow<UpdateChannel?> = dataStore.data.map { preferences ->
        UpdateChannel.fromWireValue(preferences[UpdateChannelKey])
    }

    /** 持久化更新渠道；返回即代表写入完成。 */
    suspend fun setUpdateChannel(channel: UpdateChannel) {
        dataStore.edit { preferences ->
            preferences[UpdateChannelKey] = channel.wireValue
        }
    }
}