package com.cocwar.next.core.database

import android.content.Context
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
 * v5 → v6 迁移测试（上传行溯源图，PRD 8.2 / 8.4 / FR-7.7）。
 *
 * 用导出的 v5 schema 手工建真实 SQLite 库 → 插入一行既有战报 →
 * 执行 [DatabaseMigrations.MIGRATION_5_6] → 断言：
 * 1. 既有战报原样保留（迁移不触碰历史数据）；
 * 2. 新表 recognition_traces 存在，列与 v6 schema 一致；
 * 3. batch_id 唯一索引生效（同批次不能有两张溯源图）、event_id 可为 NULL；
 * 4. 导出的 v6 schema 包含该表。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationV6Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName: String = "migration-5-6-test.db"
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var database: SupportSQLiteDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(5) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            readSchema(5)["entities"]!!.jsonArray.forEach { element ->
                                val entity = element.jsonObject
                                val tableName = entity["tableName"]!!.jsonPrimitive.content
                                db.execSQL(
                                    entity["createSql"]!!.jsonPrimitive.content
                                        .replace(TABLE_NAME_PLACEHOLDER, tableName),
                                )
                                // 没有索引的实体（如 screenshot_batches）在 schema 里没有 indices 键。
                                entity["indices"]?.jsonArray?.forEach { index ->
                                    db.execSQL(
                                        index.jsonObject["createSql"]!!.jsonPrimitive.content
                                            .replace(TABLE_NAME_PLACEHOLDER, tableName),
                                    )
                                }
                            }
                            db.execSQL(
                                "INSERT INTO war_events (id, external_key, name, type, round, " +
                                    "clan_total_stars, clan_total_destruction, is_sample, " +
                                    "created_at, imported_at, source_batch_id) VALUES " +
                                    "('evt-v5', 'evt-v5', '0260302', 'war', 0, 7, '80.0%', 0, " +
                                    "1700000000000, 1700000000000, 'batch-v5')",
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
        DatabaseMigrations.MIGRATION_5_6.migrate(database)
    }

    @After
    fun tearDown() {
        if (::helper.isInitialized) helper.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `v5 到 v6 迁移保留既有战报`() {
        database.query(
            "SELECT name, clan_total_stars, source_batch_id FROM war_events WHERE id = 'evt-v5'",
        ).use { cursor ->
            assertTrue("v5 战报在迁移后必须仍存在", cursor.moveToFirst())
            assertEquals("0260302", cursor.getString(0))
            assertEquals(7, cursor.getInt(1))
            assertEquals("batch-v5", cursor.getString(2))
        }
    }

    @Test
    fun `recognition_traces 表存在且列与 v6 schema 一致`() {
        val columns = tableColumns("recognition_traces").associateBy { it["name"] }
        assertEquals("TEXT", columns["trace_id"]!!["type"])
        assertEquals("TEXT", columns["batch_id"]!!["type"])
        assertEquals("TEXT", columns["kind"]!!["type"])
        assertEquals("TEXT", columns["file_name"]!!["type"])
        assertEquals("INTEGER", columns["row_count"]!!["type"])
        assertEquals("INTEGER", columns["width"]!!["type"])
        assertEquals("INTEGER", columns["height"]!!["type"])
        assertEquals("INTEGER", columns["bytes"]!!["type"])
        assertEquals("INTEGER", columns["created_at"]!!["type"])
        assertEquals("TEXT", columns["event_id"]!!["type"])
        assertEquals("1", columns["trace_id"]!!["pk"])
    }

    @Test
    fun `溯源行可写可读且 event_id 允许 NULL`() {
        database.execSQL(
            "INSERT INTO recognition_traces " +
                "(trace_id, batch_id, kind, file_name, row_count, width, height, bytes, created_at, event_id) " +
                "VALUES ('t1', 'batch-1', 'war', 'war_batch-1.jpg', 35, 1080, 4600, 524288, " +
                "1700000000000, NULL)",
        )
        database.query(
            "SELECT kind, row_count, event_id FROM recognition_traces WHERE trace_id = 't1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("war", cursor.getString(0))
            assertEquals(35, cursor.getInt(1))
            assertTrue("未绑战报的溯源图 event_id 必须为 NULL", cursor.isNull(2))
        }
    }

    @Test
    fun `同批次不能有两张溯源图`() {
        database.execSQL(
            "INSERT INTO recognition_traces " +
                "(trace_id, batch_id, kind, file_name, row_count, width, height, bytes, created_at, event_id) " +
                "VALUES ('t2', 'batch-dup', 'war', 'war_batch-dup.jpg', 35, 1080, 4600, 1, " +
                "1700000000000, NULL)",
        )
        var rejected = false
        try {
            database.execSQL(
                "INSERT INTO recognition_traces " +
                    "(trace_id, batch_id, kind, file_name, row_count, width, height, bytes, created_at, event_id) " +
                    "VALUES ('t3', 'batch-dup', 'war', 'war_batch-dup2.jpg', 35, 1080, 4600, 1, " +
                    "1700000000000, NULL)",
            )
        } catch (e: Exception) {
            rejected = true
        }
        assertTrue("batch_id 唯一索引必须拒绝同批次第二张溯源图", rejected)
    }

    @Test
    fun `导出的 v6 schema 包含溯源表`() {
        val entities = readSchema(6)["entities"]!!.jsonArray.map { it.jsonObject }
        val table = entities.firstOrNull {
            it["tableName"]!!.jsonPrimitive.content == "recognition_traces"
        }
        assertNotNull("v6 schema 必须包含 recognition_traces", table)
        val names = table!!["fields"]!!.jsonArray.map {
            it.jsonObject["columnName"]!!.jsonPrimitive.content
        }
        assertTrue(
            names.containsAll(
                listOf("trace_id", "batch_id", "kind", "file_name", "row_count", "event_id"),
            ),
        )
    }

    private fun tableColumns(table: String): List<Map<String, String>> {
        val out = mutableListOf<Map<String, String>>()
        database.query("PRAGMA table_info(`" + table + "`)").use { cursor ->
            while (cursor.moveToNext()) {
                out += mapOf(
                    "name" to (cursor.getString(cursor.getColumnIndex("name")) ?: ""),
                    "type" to (cursor.getString(cursor.getColumnIndex("type")) ?: ""),
                    "pk" to cursor.getInt(cursor.getColumnIndex("pk")).toString(),
                )
            }
        }
        return out
    }

    private fun readSchema(version: Int): JsonObject {
        val relative = "schemas/" + WarToolDatabase::class.java.canonicalName + "/" + version + ".json"
        val file = File(relative).takeIf { it.isFile } ?: File("app/" + relative)
        assertTrue("schema 文件必须入库：" + file.absolutePath, file.isFile)
        return Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
    }

    private companion object {
        /** Room 导出的 createSql 里的表名占位符。 */
        val TABLE_NAME_PLACEHOLDER: String = "$" + "{TABLE_NAME}"
    }
}
