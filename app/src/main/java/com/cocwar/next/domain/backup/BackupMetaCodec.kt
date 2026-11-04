package com.cocwar.next.domain.backup

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * meta.json 的编解码（PRD 7.3）。
 *
 * 字段全部是诊断信息：缺失/损坏/字段缺失都不影响还原（PRD 7.1 规定 `meta = null`）。
 * 版本规则（PRD 7.3）：
 * - `formatVersion` 缺失或非数字 ⇒ 当作 1；
 * - `formatVersion` > 当前支持版本 ⇒ 仍尝试导入，由 [BackupReader] 写入
 *   [BackupContent.formatVersionWarning]；
 * - `counts` 与解析结果不一致只给 warning，不阻断（由 [BackupReader] 处理）。
 *
 * `decodeOrNull` 的返回约定：整段不是合法 JSON / 根不是对象 / 对象里没有任何已知字段
 * （例如 `{}`）⇒ null；否则返回 [BackupMeta]，其中缺失的可选字段为 null、
 * `formatVersion` 缺省为 1。
 */
object BackupMetaCodec {

    private val KNOWN_KEYS = setOf(
        "formatVersion",
        "app",
        "appVersion",
        "exportedAt",
        "counts",
        "logicalHash",
    )

    private const val BOM = '\uFEFF'

    /** 生成 meta.json 文本（纯 JSON，不含 BOM；BOM 由 ZIP 条目编码负责不了，meta 不带 BOM）。 */
    fun encode(meta: BackupMeta): String = buildJsonObject {
        put("formatVersion", meta.formatVersion)
        meta.app?.let { put("app", it) }
        meta.appVersion?.let { put("appVersion", it) }
        meta.exportedAt?.let { put("exportedAt", it) }
        meta.counts?.let { counts ->
            put(
                "counts",
                buildJsonObject {
                    put("events", counts.events)
                    put("members", counts.members)
                    put("roster", counts.roster)
                },
            )
        }
        meta.logicalHash?.let { put("logicalHash", it) }
    }.toString()

    /**
     * 容错解码：任何损坏/不认识的形状都返回 null，绝不抛异常（PRD 7.1 / 7.3）。
     */
    fun decodeOrNull(text: String): BackupMeta? {
        val trimmed = text.removePrefix(BOM.toString()).trim()
        if (trimmed.isEmpty()) return null
        val root = runCatching { Json.parseToJsonElement(trimmed) }.getOrNull() as? JsonObject ?: return null
        if (root.keys.none { it in KNOWN_KEYS }) return null

        return BackupMeta(
            formatVersion = root.intField("formatVersion") ?: 1,
            app = root.stringField("app"),
            appVersion = root.stringField("appVersion"),
            exportedAt = (root["exportedAt"] as? JsonPrimitive)?.longOrNull,
            counts = root.countsField(),
            logicalHash = root.stringField("logicalHash"),
        )
    }

    private fun JsonObject.intField(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull

    private fun JsonObject.stringField(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun JsonObject.countsField(): BackupCounts? {
        val counts = this["counts"] as? JsonObject ?: return null
        val events = counts.intField("events") ?: return null
        val members = counts.intField("members") ?: return null
        val roster = counts.intField("roster") ?: return null
        return BackupCounts(events = events, members = members, roster = roster)
    }
}
