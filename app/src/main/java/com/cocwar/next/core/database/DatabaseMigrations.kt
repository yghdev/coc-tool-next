package com.cocwar.next.core.database

import androidx.room.migration.Migration

/**
 * schema 迁移注册表（PRD 8.2 可靠性 / 8.4 可维护性）。
 *
 * 当前 schema 基线为 v1（[WarToolDatabase.VERSION]），没有历史版本，因此 [ALL] 为空。
 *
 * **今后每次修改 Entity / 索引 / 表结构必须同批完成**：
 * 1. 提升 `WarToolDatabase` 的 version；
 * 2. 在本文件新增 `Migration(n, n + 1)` 并加入 [ALL]；
 * 3. 运行构建导出新的 `app/schemas/…/n+1.json` 并入库（schema 是迁移测试的输入）；
 * 4. 在迁移测试里用 `MigrationTestHelper` 从旧版本建库 → `runMigrationsAndValidate`
 *    验证表结构与数据迁移。
 *
 * **禁止 `fallbackToDestructiveMigration`**：破坏性回退会在版本升级时静默清空用户战报，
 * 这是本产品「Room 是唯一权威、备份是唯一后路」定位下不可接受的失败模式。
 */
object DatabaseMigrations {

    /** 首次发布（阶段一）的 schema 基线。 */
    const val BASELINE_VERSION: Int = 1

    /** 按 `startVersion` 升序登记的全部迁移；v1 阶段为空。 */
    val ALL: Array<Migration> = emptyArray()

    /**
     * 计算 [fromVersion] → [toVersion] 需要的迁移链。
     *
     * - 版本相同返回空链（无需迁移）；
     * - 找不到某一步时返回 null，由装配方明确失败，**绝不**退化成清库重建。
     */
    fun findPath(fromVersion: Int, toVersion: Int): List<Migration>? {
        if (fromVersion == toVersion) return emptyList()
        if (fromVersion > toVersion) return null
        val path = mutableListOf<Migration>()
        var current = fromVersion
        while (current < toVersion) {
            val next = ALL.firstOrNull { it.startVersion == current } ?: return null
            path += next
            current = next.endVersion
        }
        return path
    }
}
