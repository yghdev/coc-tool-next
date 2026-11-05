package com.cocwar.next.data.cloud

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** 对称加解密的抽象：生产用 Android Keystore；单测可注入内存 fake（不依赖真实 Keystore）。 */
interface CloudKeyCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(ciphertext: String): String
}

/**
 * Android Keystore AES/GCM 实现（M4）。
 *
 * - 密钥常驻 Keystore（别名固定），明文 Key 只在本进程内存短暂出现；
 * - 加密结果格式：`Base64(iv || ciphertext)`（GCM 的 IV 由 Cipher 生成，必须随文保存）；
 * - 不做任何日志输出，异常向上抛由调用方决定「视为无 Key」还是提示。
 */
@Singleton
class AndroidKeystoreKeyCipher @Inject constructor() : CloudKeyCipher {

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val packed = cipher.iv + ciphertext
        return Base64.getEncoder().encodeToString(packed)
    }

    override fun decrypt(ciphertext: String): String {
        val packed = Base64.getDecoder().decode(ciphertext)
        require(packed.size > IV_SIZE_BYTES) { "加密数据长度异常" }
        val iv = packed.copyOfRange(0, IV_SIZE_BYTES)
        val payload = packed.copyOfRange(IV_SIZE_BYTES, packed.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(payload), Charsets.UTF_8)
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { entry ->
            return entry.secretKey
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_SIZE_BITS)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE: String = "AndroidKeyStore"
        const val KEY_ALIAS: String = "coc_cloud_api_key_v1"
        const val TRANSFORMATION: String = "AES/GCM/NoPadding"
        const val TAG_BITS: Int = 128
        const val IV_SIZE_BYTES: Int = 12
        const val KEY_SIZE_BITS: Int = 256
    }
}
