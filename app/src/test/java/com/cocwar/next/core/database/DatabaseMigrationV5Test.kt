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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * v4 → v5 迁移测试（允许成员同名、取消自动编号，PRD 4.6.4 / 8.2 / 8.4）。
 *
 * 这是唯一一跳**破坏性索引变更**（DROP INDEX ... IF EXISTS）：索引名写错时
 * `IF EXISTS` 会静默成功，老库升级后仍然禁止同名成员，用户从此加不了同名的人。
 * 因此必须用导出的 v4 schema 建真库 → 跑迁移 → 断言「唯一索引确实没了」。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationV5Test {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val databaseName: String = "migration-4-5-test.db"
    private lateinit var helper: SupportSQLiteOpenHelper
    private lateinit var database: SupportSQLiteDatabase

    @Before
    fun setUp() {
        context.deleteDatabase(databaseName)
        helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(databaseName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(4) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            readSchema(4)["entities"]!!.jsonArray.forEach { element ->
                                val entity = element.jsonObject
                                val tableName = entity["tableName"]!!.jsonPrimitive.content
                                db.execSQL(
                                    entity["createSql"]!!.jsonPrimitive.content
                                        .replace(TABLE_NAME_PLACEHOLDER, tableName),
                                )
                                entity["indices"]?.jsonArray?.forEach { index ->
                                    db.execSQL(
                                        index.jsonObject["createSql"]!!.jsonPrimitive.content
                                            .replace(TABLE_NAME_PLACEHOLDER, tableName),
                                    )
                                }
                            }
                            // 迁移前的既有数据：两个不同身份，外加一场战报与参战行。
                            db.execSQL(
                                "INSERT INTO members (id, key, canonical_name, created_at) VALUES " +
                                    "(1, 'key-a', '余味', 1700000000000)",
                            )
                            db.execSQL(
                                "INSERT INTO members (id, key, canonical_name, created_at) VALUES " +
                                    "(2, 'key-b', '白露', 1700000000000)",
                            )
                            db.execSQL(
                                "INSERT INTO war_events (id, external_key, name, type, round, " +
                                    "clan_total_stars, clan_total_destruction, is_sample, " +
                                    "created_at, imported_at, source_batch_id) VALUES " +
                                    "('evt-v4', 'evt-v4', '0260401', 'war', 0, 5, '75.0%', 0, " +
                                    "1700000000000, 1700000000000, NULL)",
                            )
                            db.execSQL(
                                "INSERT INTO war_members (id, event_id, member_id, raw_name, " +
                                    "player_name, rank, role_snapshot, total_stars, link_status) " +
                                    "VALUES (1, 'evt-v4', 1, '余味', '余味', 1, 'leader', 5, 'CONFIRMED')",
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
        DatabaseMigrations.MIGRATION_4_5.migrate(database)
    }

    @After
    fun tearDown() {
        if (::helper.isInitialized) helper.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `v4 到 v5 迁移保留既有身份与战报`() {
        database.query(
            "SELECT id, canonical_name FROM members ORDER BY id",
        ).use { cursor ->
            assertTrue("既有身份必须原样保留", cursor.moveToFirst())
            assertEquals(1, cursor.getInt(0))
            assertEquals("余味", cursor.getString(1))
            assertTrue(cursor.moveToNext())
            assertEquals("白露", cursor.getString(1))
            assertEquals("迁移不能新增或删除身份", 2, cursor.count)
        }
        database.query(
            "SELECT player_name, rank FROM war_members WHERE event_id = 'evt-v4'",
        ).use { cursor ->
            assertTrue("既有参战行必须保留", cursor.moveToFirst())
            assertEquals("余味", cursor.getString(0))
            assertEquals(1, cursor.getInt(1))
        }
    }

    @Test
    fun `members 的 canonical_name 唯一索引已被移除`() {
        val uniqueOnName = uniqueIndexesOn("members").filter { it.contains("canonical_name") }
        assertTrue(
            "v5 必须移除 members.canonical_name 的唯一索引，实际仍有：$uniqueOnName",
            uniqueOnName.isEmpty(),
        )
        // 同名成员现在必须能插进去——这正是 v5 的目的。
        database.execSQL(
            "INSERT INTO members (id, key, canonical_name, created_at) VALUES " +
                "(3, 'key-c', '余味', 1700000000000)",
        )
        database.query("SELECT COUNT(*) FROM members WHERE canonical_name = '余味'")
            .use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("同名成员必须允许共存", 2, cursor.getInt(0))
            }
    }

    @Test
    fun `war_members 的 event_id 加 player_name 唯一索引已被移除`() {
        val unique = uniqueIndexesOn("war_members").filter { it.contains("player_name") }
        assertTrue(
            "v5 必须移除 war_members(event_id, player_name) 的唯一索引，实际仍有：$unique",
            unique.isEmpty(),
        )
        // 同一场里两行同名（同名成员）现在必须允许。
        database.execSQL(
            "INSERT INTO war_members (id, event_id, member_id, raw_name, player_name, rank, " +
                "role_snapshot, total_stars, link_status) VALUES " +
                "(2, 'evt-v4', 3, '余味', '余味', 2, 'member', 0, 'CONFIRMED')",
        )
        database.query(
            "SELECT COUNT(*) FROM war_members WHERE event_id = 'evt-v4' AND player_name = '余味'",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("同场同名参战行必须允许共存", 2, cursor.getInt(0))
        }
    }

    @Test
    fun `canonical_name 普通索引仍然存在`() {
        val names = allIndexNamesOn("members")
        assertTrue(
            "迁移只应去掉唯一性，不能连普通索引一起删（PRD 6.5 按名字查询）：$names",
            names.contains("index_members_canonical_name"),
        )
    }

    /** 读取该表上仍带唯一约束的索引名与列，格式 `索引名(列,列)`。 */
    private fun uniqueIndexesOn(table: String): List<String> =
        indexRows(table).filter { it.unique }.map { it.describe() }

    private fun allIndexNamesOn(table: String): List<String> =
        indexRows(table).map { it.name }

    private fun indexRows(table: String): List<IndexRow> {
        val out = mutableListOf<IndexRow>()
        database.query("PRAGMA index_list(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            val uniqueIdx = cursor.getColumnIndex("unique")
            while (cursor.moveToNext()) {
                val name = cursor.getString(nameIdx) ?: continue
                val unique = cursor.getInt(uniqueIdx) != 0
                val columns = mutableListOf<String>()
                database.query("PRAGMA index_info(`$name`)").use { info ->
                    val colIdx = info.getColumnIndex("name")
                    while (info.moveToNext()) {
                        info.getString(colIdx)?.let { columns += it }
                    }
                }
                out += IndexRow(name, unique, columns)
            }
        }
        return out
    }

    private data class IndexRow(
        val name: String,
        val unique: Boolean,
        val columns: List<String>,
    ) {
        fun describe(): String = name + "(" + columns.joinToString(",") + ")"
    }

    private fun readSchema(version: Int): JsonObject {
        val relative = "schemas/" + WarToolDatabase::class.java.canonicalName + "/" + version + ".json"
        val file = File(relative).takeIf { it.isFile } ?: File("app/" + relative)
        assertTrue("schema 文件必须入库：" + file.absolutePath, file.isFile)
        return Json.parseToJsonElement(file.readText()).jsonObject["database"]!!.jsonObject
    }

    private companion object {
        /** Room 导出的 createSql 里的表名占位符。 */
        const val TABLE_NAME_PLACEHOLDER: String = "${"$"}{TABLE_NAME}"
    }
}
