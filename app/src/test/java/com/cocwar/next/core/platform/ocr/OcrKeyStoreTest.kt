package com.cocwar.next.core.platform.ocr

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.cocwar.next.core.datastore.SettingsDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * OCR API Key 存取层的验收测试（v3.5 FR-7 / PRD 7.8）：
 * 明文只在内存出现一次，落盘必须是密文；密文损坏按「未配置」降级。
 */
class OcrKeyStoreTest {

    private fun store(vault: OcrKeyVault): OcrKeyStore =
        OcrKeyStore(SettingsDataStore(InMemoryPreferencesDataStore()), vault)

    @Test
    fun saveThenLoadRoundTrip() = runTest {
        val keyStore = store(SuffixVault())
        keyStore.save(OcrEngineKind.DASHSCOPE, "  sk-abc  ")
        assertEquals("sk-abc", keyStore.load(OcrEngineKind.DASHSCOPE))
        assertTrue(keyStore.isConfigured(OcrEngineKind.DASHSCOPE))
        assertFalse(keyStore.hasNone())
    }

    @Test
    fun plainKeyNeverHitsDisk() = runTest {
        val fake = InMemoryPreferencesDataStore()
        val keyStore = OcrKeyStore(SettingsDataStore(fake), SuffixVault())
        keyStore.save(OcrEngineKind.DASHSCOPE, "sk-secret")
        val blob = fake.peek("ocr_dashscope_key")
        assertEquals("密文应带加密痕迹", "enc:sk-secret", blob)
    }

    @Test
    fun blankSaveClearsKey() = runTest {
        val keyStore = store(SuffixVault())
        keyStore.save(OcrEngineKind.DASHSCOPE, "sk-abc")
        keyStore.save(OcrEngineKind.DASHSCOPE, "   ")
        assertNull(keyStore.load(OcrEngineKind.DASHSCOPE))
    }

    @Test
    fun clearRemovesKey() = runTest {
        val keyStore = store(SuffixVault())
        keyStore.save(OcrEngineKind.DASHSCOPE, "sk-abc")
        keyStore.clear(OcrEngineKind.DASHSCOPE)
        assertNull(keyStore.load(OcrEngineKind.DASHSCOPE))
        assertTrue(keyStore.hasNone())
    }

    @Test
    fun observeConfiguredFollowsSaveAndClear() = runTest {
        val keyStore = store(SuffixVault())
        assertFalse(keyStore.observeConfigured(OcrEngineKind.DASHSCOPE).first())
        keyStore.save(OcrEngineKind.DASHSCOPE, "sk-abc")
        assertTrue(keyStore.observeConfigured(OcrEngineKind.DASHSCOPE).first())
        keyStore.clear(OcrEngineKind.DASHSCOPE)
        assertFalse(keyStore.observeConfigured(OcrEngineKind.DASHSCOPE).first())
    }

    @Test
    fun undecryptableBlobTreatedAsUnconfigured() = runTest {
        val keyStore = store(BrokenVault())
        keyStore.save(OcrEngineKind.DASHSCOPE, "sk-abc")
        assertNull(keyStore.load(OcrEngineKind.DASHSCOPE))
        assertFalse(keyStore.isConfigured(OcrEngineKind.DASHSCOPE))
    }

    @Test
    fun vaultFailurePreventsSaving() {
        val keyStore = store(NullEncryptVault())
        val ex = assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { keyStore.save(OcrEngineKind.DASHSCOPE, "sk-abc") }
        }
        assertEquals("本机安全存储不可用，无法保存 API Key", ex.message)
    }
}

/** 假加密：enc: 前缀，可逆。 */
private class SuffixVault : OcrKeyVault {
    override fun encrypt(plain: String): String = "enc:" + plain
    override fun decrypt(blob: String): String? = blob.removePrefix("enc:")
}

/** 假加密但解密永远失败：模拟密文损坏 / Keystore 不可解密。 */
private class BrokenVault : OcrKeyVault {
    override fun encrypt(plain: String): String = "enc:" + plain
    override fun decrypt(blob: String): String? = null
}

/** 假加密但加密永远失败：模拟 Keystore 不可用。 */
private class NullEncryptVault : OcrKeyVault {
    override fun encrypt(plain: String): String? = null
    override fun decrypt(blob: String): String? = null
}

/** 内存版偏好存储：与导入页测试夹具同一形态（测试包内复制，避免跨包可见性）。 */
private class InMemoryPreferencesDataStore : DataStore<Preferences> {

    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> = state

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        val next = transform(state.value)
        state.value = next
        return next
    }

    /** 测试专用：不经解密直接读落盘值，验证「明文不落盘」。 */
    fun peek(key: String): String? = state.value[androidx.datastore.preferences.core.stringPreferencesKey(key)]
}