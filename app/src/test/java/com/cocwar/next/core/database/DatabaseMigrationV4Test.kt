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
 * v3 → v4 迁移测试（花名册截图分类，PRD 8.2 / 8.4：改 schema 必须带迁移测试）。
 *
 * 用导出的 v3 schema 手工建真实 SQLite 库 → 插入一行既有战报 →
 * 执行 [DatabaseMigrations.MIGRATION_3_4] → 断言：
 * 1. 既有战报原样保留；
 * 2. 新表 screenshot_batches 存在，列与 v4 schema 一致；
 * 3. 索引行可写可读，confidence/roster_updated_at 允许 NULL。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationV4Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName: String = "migration-3-4-test.db"
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var database: SupportSQLiteDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(3) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            readSchema(3)["entities"]!!.jsonArray.forEach { element ->
                                val entity = element.jsonObject
                                val tableName = entity["tableName"]!!.jsonPrimitive.content
                                db.execSQL(
                                    entity["createSql"]!!.jsonPrimitive.content
                                        .replace(TABLE_NAME_PLACEHOLDER, tableName),
                                )
                                entity["indices"]!!.jsonArray.forEach { index ->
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
                                    "('evt-v3', 'evt-v3', '0260301', 'war', 0, 5, '75.0%', 0, " +
                                    "1700000000000, 1700000000000, NULL)",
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
        DatabaseMigrations.MIGRATION_3_4.migrate(database)
    }

    @After
    fun tearDown() {
        if (::helper.isInitialized) helper.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `v3 到 v4 迁移保留既有战报`() {
        database.query(
            "SELECT name, clan_total_stars, source_batch_id FROM war_events WHERE id = 'evt-v3'",
        ).use { cursor ->
            assertTrue("v3 战报在迁移后必须仍存在", cursor.moveToFirst())
            assertEquals("0260301", cursor.getString(0))
            assertEquals(5, cursor.getInt(1))
            assertTrue("既有场次的 source_batch_id 必须仍为 NULL", cursor.isNull(2))
        }
    }

    @Test
    fun `screenshot_batches 表存在且列与 v4 schema 一致`() {
        val columns = tableColumns("screenshot_batches").associateBy { it["name"] }
        assertEquals("TEXT", columns["batch_id"]!!["type"])
        assertEquals("TEXT", columns["kind"]!!["type"])
        assertEquals("TEXT", columns["source"]!!["type"])
        assertEquals("REAL", columns["confidence"]!!["type"])
        assertEquals("INTEGER", columns["captured_at"]!!["type"])
        assertEquals("INTEGER", columns["roster_updated_at"]!!["type"])
        assertEquals("1", columns["batch_id"]!!["pk"])
    }

    @Test
    fun `索引行可写可读且可空字段允许 NULL`() {
        database.execSQL(
            "INSERT INTO screenshot_batches " +
                "(batch_id, kind, source, confidence, captured_at, roster_updated_at) " +
                "VALUES ('batch-1', 'ROSTER', 'AUTO', NULL, 1700000000000, NULL)",
        )
        database.query(
            "SELECT kind, source, confidence, roster_updated_at FROM screenshot_batches " +
                "WHERE batch_id = 'batch-1'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("ROSTER", cursor.getString(0))
            assertEquals("AUTO", cursor.getString(1))
            assertTrue(cursor.isNull(2))
            assertTrue(cursor.isNull(3))
        }
    }

    @Test
    fun `导出的 v4 schema 包含截图索引表`() {
        val entities = readSchema(4)["entities"]!!.jsonArray.map { it.jsonObject }
        val table = entities.firstOrNull {
            it["tableName"]!!.jsonPrimitive.content == "screenshot_batches"
        }
        assertNotNull("v4 schema 必须包含 screenshot_batches", table)
        val names = table!!["fields"]!!.jsonArray.map {
            it.jsonObject["columnName"]!!.jsonPrimitive.content
        }
        assertTrue(names.containsAll(listOf("batch_id", "kind", "source", "confidence", "captured_at")))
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
