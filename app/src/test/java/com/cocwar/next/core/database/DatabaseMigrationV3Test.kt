package com.cocwar.next.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * v2 → v3 迁移测试（阶段3A，PRD 8.2 可靠性 / 8.4 可维护性：改 schema 必须带迁移测试）。
 *
 * 与 [DatabaseMigrationTest] 同一套做法（本环境 `MigrationTestHelper` 读不到 test assets，
 * 见该文件顶部说明）：用 v2 的 schema JSON 手工建一个**真实 v2 SQLite 库** → 插入一行
 * 既有战报 → 执行 [DatabaseMigrations.MIGRATION_2_3] → 断言：
 * 1. 既有数据未丢，新列 `source_batch_id` 存在且可空（默认 NULL）；
 * 2. UNIQUE 索引真实落库，且索引名 / 列与导出的 v3 schema 一致；
 * 3. 多行 NULL 允许共存（「没有批次」的场次不受唯一约束影响）；
 * 4. 重复的非空批次值由数据库自己拒绝（1:1 的根基）。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationV3Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName: String = "migration-2-3-test.db"
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var database: SupportSQLiteDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            readSchema(2)["entities"]!!.jsonArray.forEach { element ->
                                val entity = element.jsonObject
                                val tableName = entity["tableName"]!!.jsonPrimitive.content
                                db.execSQL(
                                    entity["createSql"]!!.jsonPrimitive.content
                                        .replace("\${TABLE_NAME}", tableName),
                                )
                                entity["indices"]!!.jsonArray.forEach { index ->
                                    db.execSQL(
                                        index.jsonObject["createSql"]!!.jsonPrimitive.content
                                            .replace("\${TABLE_NAME}", tableName),
                                    )
                                }
                            }
                            // v2 既有战报：升级后必须原样保留，且新列为 NULL。
                            db.execSQL(
                                "INSERT INTO war_events (id, external_key, name, type, round, " +
                                    "clan_total_stars, clan_total_destruction, is_sample, " +
                                    "created_at, imported_at) VALUES " +
                                    "('evt-v2', 'evt-v2', '0260301', 'war', 0, 5, '75.0%', 0, " +
                                    "1700000000000, 1700000000000)",
                            )
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = Unit
                    },
                )
                .build(),
        )
        database = helper.writableDatabase
        DatabaseMigrations.MIGRATION_2_3.migrate(database)
    }

    @After
    fun tearDown() {
        if (::helper.isInitialized) helper.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `v2 到 v3 迁移保留既有战报并新增可空列`() {
        database.query(
            "SELECT name, clan_total_stars, source_batch_id FROM war_events WHERE id = 'evt-v2'",
        ).use { cursor ->
            assertTrue("v2 战报在迁移后必须仍存在", cursor.moveToFirst())
            assertEquals("0260301", cursor.getString(0))
            assertEquals(5, cursor.getInt(1))
            assertTrue("既有场次的 source_batch_id 必须为 NULL", cursor.isNull(2))
        }

        val column = tableColumn("source_batch_id")
        assertNotNull("迁移后 war_events 必须存在 source_batch_id 列", column)
        assertEquals("列类型必须是 TEXT", "TEXT", column!!["type"])
        assertEquals("列必须可空（NOT NULL = 0）", "0", column["notnull"])
        assertEquals("列默认值必须是 NULL", "NULL", column["dflt_value"])
    }

    @Test
    fun `source_batch_id 唯一索引真实落库`() {
        val sql = indexSql("index_war_events_source_batch_id")
        assertNotNull("缺少唯一索引 index_war_events_source_batch_id", sql)
        assertTrue("索引必须是 UNIQUE：$sql", sql!!.contains("UNIQUE INDEX"))
        assertTrue("索引必须建在 source_batch_id 上：$sql", sql.contains("source_batch_id"))
    }

    @Test
    fun `多个 NULL 允许共存`() {
        insertEvent(id = "evt-null-1", batchId = null)
        insertEvent(id = "evt-null-2", batchId = null)
        assertEquals(3, countAll())
        assertEquals(3, countByBatchIsNull())
    }

    @Test
    fun `重复的非空批次被数据库拒绝`() {
        insertEvent(id = "evt-batch-1", batchId = "batch-1")

        val failure = runCatching { insertEvent(id = "evt-batch-2", batchId = "batch-1") }
            .exceptionOrNull()
        assertTrue(
            "重复批次必须抛约束冲突，实际：$failure",
            failure is SQLiteConstraintException,
        )
        assertEquals("冲突行不能落库", 1, countByBatch("batch-1"))
    }

    @Test
    fun `导出的 v3 schema 与迁移落地的列和索引一致`() {
        val warEvents = readSchema(WarToolDatabase.VERSION)["entities"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["tableName"]!!.jsonPrimitive.content == "war_events" }

        val field = warEvents["fields"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["columnName"]!!.jsonPrimitive.content == "source_batch_id" }
        assertEquals("TEXT", field["affinity"]!!.jsonPrimitive.content)
        // Room 导出可空列时省略 `notNull` 键（缺省即 false），所以缺键也算可空。
        assertEquals(
            "列必须可空（notNull 缺省 = false）",
            "false",
            field["notNull"]?.jsonPrimitive?.content ?: "false",
        )

        val indexNames = warEvents["indices"]!!.jsonArray
            .map { it.jsonObject["name"]!!.jsonPrimitive.content }
        assertTrue(
            "导出 schema 必须登记唯一索引：$indexNames",
            indexNames.contains("index_war_events_source_batch_id"),
        )
    }

    private fun insertEvent(id: String, batchId: String?) {
        database.execSQL(
            "INSERT INTO war_events (id, external_key, name, type, round, clan_total_stars, " +
                "clan_total_destruction, is_sample, created_at, imported_at, source_batch_id) " +
                "VALUES (?, ?, '0260302', 'war', 0, 0, '0%', 0, 1700000100000, 1700000100000, ?)",
            arrayOf<Any?>(id, id, batchId),
        )
    }

    private fun countAll(): Int = count("SELECT COUNT(*) FROM war_events")

    private fun countByBatchIsNull(): Int =
        count("SELECT COUNT(*) FROM war_events WHERE source_batch_id IS NULL")

    private fun countByBatch(batchId: String): Int = count(
        "SELECT COUNT(*) FROM war_events WHERE source_batch_id = ?",
        arrayOf<Any?>(batchId),
    )

    private fun count(sql: String, args: Array<Any?> = emptyArray()): Int =
        database.query(sql, args).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getInt(0)
        }

    private fun tableColumn(columnName: String): Map<String, String>? {
        database.query("PRAGMA table_info(`war_events`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) != columnName) continue
                return mapOf(
                    "type" to (cursor.getString(cursor.getColumnIndex("type")) ?: ""),
                    "notnull" to cursor.getInt(cursor.getColumnIndex("notnull")).toString(),
                    "dflt_value" to (cursor.getString(cursor.getColumnIndex("dflt_value")) ?: "NULL"),
                )
            }
        }
        return null
    }

    private fun indexSql(indexName: String): String? = database.query(
        "SELECT sql FROM sqlite_master WHERE type = 'index' AND name = ?",
        arrayOf<Any?>(indexName),
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    private fun readSchema(version: Int): JsonObject {
        val schemaFile = resolveSchemaFile(version)
        assertTrue("schema 文件必须入库：${schemaFile.absolutePath}", schemaFile.isFile)
        return Json.parseToJsonElement(schemaFile.readText()).jsonObject["database"]!!.jsonObject
    }

    private fun resolveSchemaFile(version: Int): File {
        // Gradle 单测工作目录是 app/；IDE 里可能从仓库根启动，两种都接受。
        val relative = "schemas/${WarToolDatabase::class.java.canonicalName}/$version.json"
        val fromModuleDir = File(relative)
        if (fromModuleDir.isFile) return fromModuleDir
        return File("app/$relative")
    }
}
