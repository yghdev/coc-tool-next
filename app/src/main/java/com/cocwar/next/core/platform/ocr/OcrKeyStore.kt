package com.cocwar.next.core.platform.ocr

import com.cocwar.next.core.datastore.SettingsDataStore
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** 在线识别引擎。PRD v3.12 起只有百炼一家（DeepSeek 兜底已移除）。 */
enum class OcrEngineKind(val wireValue: String) {
    DASHSCOPE("dashscope"),
    ;

    companion object {
        fun fromWireValue(value: String?): OcrEngineKind? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * OCR API Key 的存取门面：明文只进 [OcrKeyVault] 加密，落盘的永远是密文。
 *
 * 为什么单独一层：设置页只写 Key，识别引擎只读 Key，两边都不该直接碰
 * DataStore 键名与加解密细节；备份也不带走这些键（PRD 7.8，密钥不进备份）。
 */
@Singleton
class OcrKeyStore @Inject constructor(
    private val settingsDataStore: SettingsDataStore,
    private val vault: OcrKeyVault,
) {

    /** 保存（先加密再落盘）；空白串视为清除。加密失败抛异常，调用方给用户提示。 */
    suspend fun save(kind: OcrEngineKind, plain: String) {
        val trimmed = plain.trim()
        if (trimmed.isEmpty()) {
            clear(kind)
            return
        }
        val blob = vault.encrypt(trimmed) ?: error("本机安全存储不可用，无法保存 API Key")
        settingsDataStore.setOcrKeyBlob(kind.wireValue, blob)
    }

    /** 清除指定引擎的 Key。 */
    suspend fun clear(kind: OcrEngineKind) {
        settingsDataStore.setOcrKeyBlob(kind.wireValue, null)
    }

    /** 解出明文 Key；未配置 / 密文损坏 / 本机不可解密都返回 null（视为未配置）。 */
    suspend fun load(kind: OcrEngineKind): String? =
        settingsDataStore.ocrKeyBlob(kind.wireValue).first()?.let { vault.decrypt(it) }

    /** 指定引擎是否已配置（设置页状态行用）。 */
    suspend fun isConfigured(kind: OcrEngineKind): Boolean = load(kind) != null

    /** 两个引擎是否都没配置（导入页引导提示用）。 */
    suspend fun hasNone(): Boolean = OcrEngineKind.entries.all { load(it) == null }

    /** 已配置引擎的观察流（设置页展示用）。 */
    fun observeConfigured(kind: OcrEngineKind): Flow<Boolean> =
        settingsDataStore.ocrKeyBlob(kind.wireValue).map { blob -> !blob.isNullOrBlank() }
}
