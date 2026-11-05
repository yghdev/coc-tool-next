package com.cocwar.next.data.cloud

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cocwar.next.domain.cloud.CloudConfigRepository
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 云配置仓储实现（M4）：profiles / activeProfileId / 提示词设置存 Preferences DataStore，
 * API Key 交给加密的 [CloudApiKeyStore]（**本仓储不提供读回**）。
 *
 * - 首次使用没有任何 profile ⇒ `observeProfiles()` 为空列表，UI 显示空态；
 * - 删除 active profile 时自动清空 activeProfileId；
 * - 配置 JSON 损坏时回退到空列表/默认设置，不崩溃（本地偏好，不进备份）。
 */
@Singleton
class CloudConfigRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val apiKeyStore: CloudApiKeyStore,
) : CloudConfigRepository {

    override fun observeProfiles(): Flow<List<CloudProviderProfile>> = dataStore.data.map { preferences ->
        CloudConfigCodec.decodeProfiles(preferences[PROFILES_KEY])
    }

    override fun observeActiveProfileId(): Flow<String?> = dataStore.data.map { preferences ->
        preferences[ACTIVE_PROFILE_ID_KEY]?.takeIf { it.isNotBlank() }
    }

    override fun observePromptSettings(): Flow<CloudPromptSettings> = dataStore.data.map { preferences ->
        CloudConfigCodec.decodePromptSettings(preferences[PROMPT_SETTINGS_KEY])
    }

    override suspend fun getProfile(profileId: String): CloudProviderProfile? =
        observeProfiles().first().firstOrNull { it.id == profileId }

    override suspend fun saveProfile(profile: CloudProviderProfile) {
        dataStore.edit { preferences ->
            val profiles = CloudConfigCodec.decodeProfiles(preferences[PROFILES_KEY]).toMutableList()
            val index = profiles.indexOfFirst { it.id == profile.id }
            if (index >= 0) profiles[index] = profile else profiles += profile
            preferences[PROFILES_KEY] = CloudConfigCodec.encodeProfiles(profiles)
        }
    }

    override suspend fun deleteProfile(profileId: String) {
        dataStore.edit { preferences ->
            val profiles = CloudConfigCodec.decodeProfiles(preferences[PROFILES_KEY])
                .filterNot { it.id == profileId }
            preferences[PROFILES_KEY] = CloudConfigCodec.encodeProfiles(profiles)
            if (preferences[ACTIVE_PROFILE_ID_KEY] == profileId) {
                preferences.remove(ACTIVE_PROFILE_ID_KEY)
            }
        }
        apiKeyStore.clear(profileId)
    }

    override suspend fun setActiveProfile(profileId: String?) {
        dataStore.edit { preferences ->
            if (profileId == null) {
                preferences.remove(ACTIVE_PROFILE_ID_KEY)
                return@edit
            }
            val exists = CloudConfigCodec.decodeProfiles(preferences[PROFILES_KEY])
                .any { it.id == profileId }
            if (exists) {
                preferences[ACTIVE_PROFILE_ID_KEY] = profileId
            } else {
                preferences.remove(ACTIVE_PROFILE_ID_KEY)
            }
        }
    }

    override suspend fun saveApiKey(profileId: String, apiKey: String) {
        apiKeyStore.save(profileId, apiKey)
    }

    override suspend fun hasApiKey(profileId: String): Boolean = apiKeyStore.has(profileId)

    override suspend fun clearApiKey(profileId: String) {
        apiKeyStore.clear(profileId)
    }

    override suspend fun savePromptSettings(settings: CloudPromptSettings) {
        dataStore.edit { preferences ->
            preferences[PROMPT_SETTINGS_KEY] = CloudConfigCodec.encodePromptSettings(settings)
        }
    }

    private companion object {
        /** 键名属于持久化契约：改名会让已有用户配置失效，不要随意改。 */
        val PROFILES_KEY: Preferences.Key<String> = stringPreferencesKey("cloud_profiles_json")
        val ACTIVE_PROFILE_ID_KEY: Preferences.Key<String> =
            stringPreferencesKey("cloud_active_profile_id")
        val PROMPT_SETTINGS_KEY: Preferences.Key<String> =
            stringPreferencesKey("cloud_prompt_settings_json")
    }
}
