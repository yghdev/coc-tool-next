package com.cocwar.next.data.cloud

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 云 OCR API Key 的加密存储（M4）。
 *
 * 契约（与 `CloudConfigRepository` 一致）：
 * - 对外只允许 **写入 / 检查存在 / 清除**，不通过配置仓储读回；
 * - [readForRequest] 只给 data 层的 [CloudOcrServiceImpl] 在发请求前取用，
 *   绝不暴露给 UI / ViewModel / 日志；
 * - 落盘形态是 `Base64(iv || AES-GCM(ciphertext))`，明文 Key 不写 SharedPreferences。
 */
interface CloudApiKeyStore {

    suspend fun save(profileId: String, apiKey: String)

    suspend fun has(profileId: String): Boolean

    suspend fun clear(profileId: String)

    /** 仅供 data 层 `CloudOcrServiceImpl` 内部使用；解密失败/不存在返回 null。 */
    suspend fun readForRequest(profileId: String): String?
}

/**
 * SharedPreferences + [CloudKeyCipher] 实现。
 *
 * 使用 `commit()`（同步落盘）确保「保存成功」与「后续能查到」之间没有异步窗口；
 * Key 只保存在应用私有目录。
 */
@Singleton
class EncryptedPreferencesApiKeyStore @Inject constructor(
    @ApplicationContext context: Context,
    private val cipher: CloudKeyCipher,
) : CloudApiKeyStore {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    override suspend fun save(profileId: String, apiKey: String) {
        require(profileId.isNotBlank()) { "profileId 不能为空" }
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clear(profileId)
            return
        }
        val encrypted = cipher.encrypt(trimmed)
        preferences.edit().putString(preferenceKey(profileId), encrypted).commit()
    }

    override suspend fun has(profileId: String): Boolean =
        preferences.contains(preferenceKey(profileId))

    override suspend fun clear(profileId: String) {
        preferences.edit().remove(preferenceKey(profileId)).commit()
    }

    override suspend fun readForRequest(profileId: String): String? {
        val encrypted = preferences.getString(preferenceKey(profileId), null) ?: return null
        return try {
            cipher.decrypt(encrypted)
        } catch (exception: Exception) {
            // 解密失败（如 Keystore 记录失效）按「未保存」处理，不向上泄露异常细节。
            null
        }
    }

    private fun preferenceKey(profileId: String): String = "api_key_$profileId"

    private companion object {
        const val FILE_NAME: String = "cloud_api_keys"
    }
}
