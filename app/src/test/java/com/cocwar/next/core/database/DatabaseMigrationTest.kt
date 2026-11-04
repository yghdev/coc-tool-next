package com.cocwar.next.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.data.TestDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 迁移与 schema 入库测试（PRD 8.2 可靠性 / 8.4 可维护性：每次改 schema 必须带迁移测试）。
 *
 * **本环境为什么不用 `MigrationTestHelper`**：AGP 给本地单测生成的
 * `android_merged_assets` 只包含主 source set 的 assets
 * （`build/intermediates/assets/debug/mergeDebugAssets`），
 * `sourceSets.test.assets` 里的 `app/schemas` 不会进入 Robolectric 的资源管理器，
 * 因此 `MigrationTestHelper.createDatabase` 读 `<canonicalName>/1.json` 时会
 * 抛 FileNotFoundException（阶段一不允许改 build 脚本，写集也不含它）。
 *
 * 替代方案是两条**等价且可复跑**的断言（任务书允许的降级路径）：
 * 1. `app/schemas` 里的 schema JSON 必须入库，且其 `identityHash` 必须与真实建库后
 *    `room_master_table.identity_hash` 完全一致——这正是迁移测试校验的核心
 *    （编译期 schema 与导出 schema 同源），不一致就说明改了 Entity 却没重新导出；
 * 2. [DatabaseMigrations] 必须能从基线走到当前版本，找不到路径时返回 null，
 *    绝不允许退化成语义上的「清库重建」。
 *
 * 后续接入 androidTest / 模拟器后，可把 `MigrationTestHelper` 版本原样加回本文件。
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    @Test
    fun `schema 文件已导出并包含五张业务表`() {
        val database = readExportedSchema()
        assertEquals(
            "schema 文件版本必须与数据库版本一致",
            WarToolDatabase.VERSION,
            database["version"]!!.jsonPrimitive.int,
        )
        val tableNames = database["entities"]!!.jsonArray
            .map { element -> element.jsonObject["tableName"]!!.jsonPrimitive.content }
            .toSet()
        assertEquals(
            setOf("war_events", "members", "war_members", "attacks", "roster_entries"),
            tableNames,
        )
    }

    @Test
    fun `导出的 schema 与编译期 schema 完全一致`() {
        val exportedHash = readExportedSchema()["identityHash"]!!.jsonPrimitive.content
        val database = TestDatabase.create()
        try {
            val liveHash = database
                .query("SELECT identity_hash FROM room_master_table WHERE id = 42", null)
                .use { cursor ->
                    assertTrue("room_master_table 必须存在", cursor.moveToFirst())
                    cursor.getString(0)
                }
            assertEquals(
                "导出 schema 与编译期 schema 不一致：改了 Entity/索引却没重新导出 app/schemas",
                exportedHash,
                liveHash,
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun `迁移注册表可覆盖基线到当前版本`() {
        assertEquals(
            "v1 基线到当前版本不需要迁移（迁移链为空但必须可解析）",
            0,
            DatabaseMigrations.findPath(
                DatabaseMigrations.BASELINE_VERSION,
                WarToolDatabase.VERSION,
            )?.size ?: -1,
        )
        assertEquals(
            "同版本不需要迁移",
            emptyList<Any>(),
            DatabaseMigrations.findPath(WarToolDatabase.VERSION, WarToolDatabase.VERSION),
        )
        if (WarToolDatabase.VERSION > DatabaseMigrations.BASELINE_VERSION) {
            assertNull(
                "降级没有迁移路径，必须明确失败而不是清库",
                DatabaseMigrations.findPath(WarToolDatabase.VERSION, DatabaseMigrations.BASELINE_VERSION),
            )
        }
        DatabaseMigrations.ALL.forEach { migration ->
            assertEquals(
                "迁移必须是相邻版本（${migration.startVersion} → ${migration.endVersion}）",
                migration.startVersion + 1,
                migration.endVersion,
            )
            assertNotNull(
                "迁移 ${migration.startVersion} → ${migration.endVersion} 未登记到 ALL",
                DatabaseMigrations.findPath(migration.startVersion, migration.endVersion),
            )
        }
    }

    private fun readExportedSchema(): JsonObject {
        val schemaFile = resolveSchemaFile(WarToolDatabase.VERSION)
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
