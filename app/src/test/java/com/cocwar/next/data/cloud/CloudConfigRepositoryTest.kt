package com.cocwar.next.data.cloud

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

/**
 * 云配置仓储 + 加密 Key 存储测试（M4）。
 *
 * - 配置（profiles / active / 提示词）走真实 Preferences DataStore（临时文件）；
 * - Key 存储走真实 SharedPreferences，加密器用可逆 fake（不依赖真实 Android Keystore）；
 * - 断言落盘值不是明文 Key，且配置仓储接口没有读回 Key 的途径。
 */
@RunWith(AndroidJUnit4::class)
class CloudConfigRepositoryTest {

    @get:Rule
    val temporaryFolder: TemporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var repository: CloudConfigRepositoryImpl
    private lateinit var keyStore: EncryptedPreferencesApiKeyStore

    @Before
    fun setUp() {
        val directory = temporaryFolder.newFolder("cloud-datastore")
        val file = File(directory, "cloud_config.preferences_pb")
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        dataStore = PreferenceDataStoreFactory.create(scope = scope) { file }
        keyStore = EncryptedPreferencesApiKeyStore(
            context = ApplicationProvider.getApplicationContext(),
            cipher = FakeCloudKeyCipher(),
        )
        repository = CloudConfigRepositoryImpl(dataStore, keyStore)
        apiKeyPreferences().edit().clear().commit()
    }

    @After
    fun tearDown() {
        scope.cancel()
    }

    @Test
    fun `首次无配置时为空列表与默认提示词`() = runBlocking {
        assertTrue(repository.observeProfiles().first().isEmpty())
        assertNull(repository.observeActiveProfileId().first())
        assertEquals(CloudPromptSettings(), repository.observePromptSettings().first())
        assertFalse(repository.hasApiKey("any-profile"))
    }

    @Test
    fun `保存与更新配置保持列表顺序`() = runBlocking {
        repository.saveProfile(profile("a", name = "A"))
        repository.saveProfile(profile("b", name = "B"))
        repository.saveProfile(profile("a", name = "A2"))

        val profiles = repository.observeProfiles().first()

        assertEquals(listOf("a", "b"), profiles.map { it.id })
        assertEquals("A2", profiles[0].name)
        assertEquals("A2", repository.getProfile("a")!!.name)
        assertNull(repository.getProfile("missing"))
    }

    @Test
    fun `active profile 仅指向已存在的配置`() = runBlocking {
        repository.saveProfile(profile("a"))
        repository.setActiveProfile("a")
        assertEquals("a", repository.observeActiveProfileId().first())

        repository.setActiveProfile("does-not-exist")
        assertNull("不存在的 active 必须清空", repository.observeActiveProfileId().first())

        repository.setActiveProfile("a")
        repository.setActiveProfile(null)
        assertNull(repository.observeActiveProfileId().first())
    }

    @Test
    fun `删除 active 配置同时清空 active 与 Key`() = runBlocking {
        repository.saveProfile(profile("a"))
        repository.setActiveProfile("a")
        repository.saveApiKey("a", "sk-secret")

        repository.deleteProfile("a")

        assertTrue(repository.observeProfiles().first().isEmpty())
        assertNull(repository.observeActiveProfileId().first())
        assertFalse("删除配置必须清理 Key", repository.hasApiKey("a"))
    }

    @Test
    fun `提示词设置可存取`() = runBlocking {
        val settings = CloudPromptSettings(
            warPrompt = "自定义战报提示词",
            rosterPrompt = "自定义花名册提示词",
            includeRoster = false,
            appendOutputContract = false,
            autoCrop = false,
        )

        repository.savePromptSettings(settings)

        assertEquals(settings, repository.observePromptSettings().first())
    }

    @Test
    fun `Key 只写查清且落盘非明文`() = runBlocking {
        repository.saveApiKey("p1", "  sk-plain-secret  ")
        assertTrue(repository.hasApiKey("p1"))

        val stored = apiKeyPreferences().getString("api_key_p1", null)
        assertTrue("必须先加密", stored != null)
        assertFalse("落盘不得是明文 Key", stored == "sk-plain-secret")
        assertEquals("encrypted::sk-plain-secret", stored)

        assertEquals("sk-plain-secret", keyStore.readForRequest("p1"))

        repository.clearApiKey("p1")
        assertFalse(repository.hasApiKey("p1"))
        assertNull(keyStore.readForRequest("p1"))
    }

    @Test
    fun `空白 Key 视为清除`() = runBlocking {
        repository.saveApiKey("p1", "sk")
        repository.saveApiKey("p1", "   ")

        assertFalse(repository.hasApiKey("p1"))
    }

    @Test
    fun `解密失败按未保存处理`() = runBlocking {
        apiKeyPreferences().edit().putString("api_key_p2", "not-a-ciphertext").commit()

        assertNull("解密失败不得崩溃或返回垃圾", keyStore.readForRequest("p2"))
        assertTrue(repository.hasApiKey("p2"))
    }

    @Test
    fun `损坏的配置 JSON 回退到空与默认值`() = runBlocking {
        dataStore.edit { preferences ->
            preferences[stringPreferencesKey("cloud_profiles_json")] = "{not-valid-json"
            preferences[stringPreferencesKey("cloud_prompt_settings_json")] = "[]"
        }

        assertTrue(repository.observeProfiles().first().isEmpty())
        assertEquals(CloudPromptSettings(), repository.observePromptSettings().first())
    }

    private fun apiKeyPreferences() = ApplicationProvider.getApplicationContext<android.content.Context>()
        .getSharedPreferences("cloud_api_keys", android.content.Context.MODE_PRIVATE)

    private fun profile(id: String, name: String = "配置$id"): CloudProviderProfile = CloudProviderProfile(
        id = id,
        name = name,
        protocol = CloudProtocol.OPENAI_CHAT,
        baseUrl = "https://api.example.com/v1",
        model = "test-model",
    )
}
