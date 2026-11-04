package com.cocwar.next.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import com.cocwar.next.core.database.DatabaseConstraints
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember

/**
 * 测试专用内存数据库工厂。
 *
 * 用**真实 SQLite**（Robolectric）验证真实 SQL：外键级联/RESTRICT、唯一索引、
 * 触发器约束都必须由数据库自己拒绝，不能用 mock 掩盖（PRD 8.3：DAO 层用真数据库测）。
 */
internal object TestDatabase {

    fun create(): WarToolDatabase =
        Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            WarToolDatabase::class.java,
        )
            .addCallback(DatabaseConstraints.callback())
            .allowMainThreadQueries()
            .build()
}

/** 读 sqlite_master 的对象名（table / index / trigger），用于断言 schema 真实落库。 */
internal fun WarToolDatabase.objectNames(type: String): Set<String> =
    query(
        "SELECT name FROM sqlite_master WHERE type = ? AND name NOT LIKE 'sqlite_%'",
        arrayOf(type),
    ).use { cursor ->
        buildSet {
            while (cursor.moveToNext()) {
                add(cursor.getString(0))
            }
        }
    }

internal fun WarToolDatabase.objectSql(type: String, name: String): String? =
    query("SELECT sql FROM sqlite_master WHERE type = ? AND name = ?", arrayOf(type, name))
        .use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

internal fun WarToolDatabase.rowCount(table: String): Int =
    query("SELECT COUNT(*) FROM $table", null).use { cursor ->
        cursor.moveToFirst()
        cursor.getInt(0)
    }

internal suspend fun WarToolDatabase.insertMember(member: Member): Long =
    memberDao().insert(MemberMapper.toEntity(member))

internal suspend fun WarToolDatabase.insertEvent(event: WarEvent) {
    warEventDao().insert(WarEventMapper.toEntity(event))
}

internal suspend fun WarToolDatabase.insertWarMember(warMember: WarMember): Long =
    warMemberDao().insert(WarMemberMapper.toEntity(warMember))

internal suspend fun WarToolDatabase.insertAttack(attack: Attack): Long =
    attackDao().insert(AttackMapper.toEntity(attack))
