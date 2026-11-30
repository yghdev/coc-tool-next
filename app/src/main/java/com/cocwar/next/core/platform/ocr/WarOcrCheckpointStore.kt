package com.cocwar.next.core.platform.ocr

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 战报 OCR 的断点缓存：按「帧名 + 行指纹 + 行号」保存已识别的行文本。
 * SharedPreferences 足够小且无需引入新依赖；识别成功后由 OcrEngine 清空。
 */
@Singleton
class WarOcrCheckpointStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(key: String): String? = prefs.getString(key, null)

    fun write(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    /**
     * 是否存在**指定命名空间**的断点。
     *
     * 战报与花名册共用同一个 SharedPreferences 文件，因此必须按前缀区分：
     * 旧实现用 `prefs.all.isNotEmpty()`，花名册识别中断后进战报识别会误报「继续上次识别」，
     * 任一引擎成功清理又会把对方的断点一起清掉。
     */
    fun hasAny(namespace: String): Boolean =
        prefs.all.keys.any { it.startsWith(namespace) }

    /** 只清指定命名空间的断点，不动另一个引擎的数据。 */
    fun clear(namespace: String) {
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(namespace) }.forEach(editor::remove)
        editor.apply()
    }

    private companion object {
        const val PREFS_NAME = "war_ocr_checkpoint"
    }
}