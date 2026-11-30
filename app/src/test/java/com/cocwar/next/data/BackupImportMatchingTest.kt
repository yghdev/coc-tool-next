package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.BackupRepositoryImpl
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.domain.backup.BackupContent
import com.cocwar.next.domain.backup.BackupCounts
import com.cocwar.next.domain.backup.BackupMeta
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 导入四步匹配、冲突默认策略与预览统计测试（PRD FR-8.2 / 11.4 场景 2–4 / 9）。
 *
 * 四步匹配：`externalKey` → 本机 id → type+createdAt 秒+标准名 → 新增；
 * 内容相同跳过、内容不同默认保留本机，只有 adoptKeys 指定的场次才采用备份。
 */
@RunWith(AndroidJUnit4::class)
class BackupImportMatchingTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: BackupRepositoryImpl
    private lateinit var eventRepository: WarEventRepositoryImpl

    @Before
    fun setUp() {
        BackupTestSupport.cleanAutoBackupDir()
        db = TestDatabase.create()
        repository = BackupTestSupport.repository(db)
        eventRepository = WarEventRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),

            traceDao = db.recognitionTraceDao(),


            store = FakeTraceStore(),
        )
    }

    @After
    fun tearDown() {
        db.close()
        BackupTestSupport.cleanAutoBackupDir()
    }

    @Test
    fun `步骤一 externalKey 命中且内容相同则跳过`() = runBlocking {
        seedBackupFixture(db)
        val content = BackupTestSupport.exportContent(repository)

        val preview = repository.previewImport(content)

        assertEquals(0, preview.newEventCount)
        assertEquals(2, preview.sameEventCount)
        assertTrue(preview.conflicts.isEmpty())

        val result = repository.importBackup(content)

        assertEquals(0, result.insertedEvents)
        assertEquals(2, result.skippedSameEvents)
        assertEquals(0, result.keptLocalConflictEvents)
        assertEquals(2, db.rowCount("war_events"))
        assertEquals(3, db.rowCount("war_members"))
    }

    @Test
    fun `步骤二 本机 id 等于备份事件ID`() = runBlocking {
        val localEvent = TestData.warEvent(id = "local-2").copy(externalKey = "LOCAL-EXT-2")
        eventRepository.saveWarEvent(localEvent, emptyList())
        val content = BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "local-2")),
            members = emptyList(),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals("步骤 2 命中后内容相同应跳过", 0, result.insertedEvents)
        assertEquals(1, result.skippedSameEvents)
        assertEquals(1, db.rowCount("war_events"))
    }

    @Test
    fun `步骤三 类型加创建时间精确到秒加标准名`() = runBlocking {
        val localEvent = TestData.warEvent(
            id = "local-3",
            createdAt = TestData.MARCH_2026_MID,
            name = "0260305",
        ).copy(externalKey = "LOCAL-EXT-3")
        eventRepository.saveWarEvent(localEvent, emptyList())
        // 备份事件ID 与 id 都不同，只能靠「同类型 + 同一秒 + 同标准名」命中。
        val content = BackupContent(
            events = listOf(
                BackupTestSupport.backupEvent(
                    eventKey = "BK-3",
                    eventName = "0260305",
                    createdAt = TestData.MARCH_2026_MID + 400L,
                ),
            ),
            members = emptyList(),
            roster = emptyList(),
        )

        val preview = repository.previewImport(content)
        assertEquals(0, preview.newEventCount)
        assertEquals(1, preview.conflicts.size)
        assertEquals("BK-3", preview.conflicts.single().externalKey)

        val result = repository.importBackup(content)
        // 命中但 createdAt 差 400ms ⇒ 业务字段不同 ⇒ 默认保留本机，不新增。
        assertEquals(0, result.insertedEvents)
        assertEquals(1, result.keptLocalConflictEvents)
        assertEquals(1, db.rowCount("war_events"))
        assertEquals(TestData.MARCH_2026_MID, db.warEventDao().getById("local-3")!!.createdAt)
    }

    @Test
    fun `步骤三要求两边都是标准名`() = runBlocking {
        val localEvent = TestData.warEvent(
            id = "local-4",
            createdAt = TestData.MARCH_2026_MID,
            name = "自定义场",
        ).copy(externalKey = "LOCAL-EXT-4")
        eventRepository.saveWarEvent(localEvent, emptyList())
        val content = BackupContent(
            events = listOf(
                BackupTestSupport.backupEvent(
                    eventKey = "BK-4",
                    eventName = "自定义场",
                    createdAt = TestData.MARCH_2026_MID,
                ),
            ),
            members = emptyList(),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals("非标准名不得走内容匹配", 1, result.insertedEvents)
        assertEquals(0, result.keptLocalConflictEvents)
        assertEquals(2, db.rowCount("war_events"))
    }

    @Test
    fun `步骤四 无匹配则新增且 id 等于备份事件ID`() = runBlocking {
        val content = BackupContent(
            events = listOf(BackupTestSupport.backupEvent(eventKey = "BK-NEW")),
            members = emptyList(),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals(1, result.insertedEvents)
        val saved = requireNotNull(db.warEventDao().getById("BK-NEW"))
        assertEquals("新增事件 id = externalKey = 备份事件ID", "BK-NEW", saved.externalKey)
        assertEquals(BackupTestSupport.FIXED_NOW, saved.importedAt)
    }

    @Test
    fun `内容不同默认保留本机`() = runBlocking {
        seedConflictLocal()
        val content = conflictContent()
        val before = db.warEventDao().getById("local-1")!!

        val preview = repository.previewImport(content)
        val result = repository.importBackup(content)

        assertEquals(0, preview.newEventCount)
        assertEquals(1, preview.conflicts.size)
        val conflict = preview.conflicts.single()
        assertEquals("EXT-1", conflict.externalKey)
        assertEquals("冲突摘要同时给出本机与备份的业务字段", 0, conflict.local.memberCount)
        assertEquals(0, conflict.backup.memberCount)
        assertEquals(TestData.MARCH_2026_START, conflict.local.createdAt)
        assertEquals(TestData.MARCH_2026_START, conflict.backup.createdAt)
        assertEquals("默认保留本机", 0, result.adoptedConflictEvents)
        assertEquals(1, result.keptLocalConflictEvents)
        assertEquals(before, db.warEventDao().getById("local-1"))
        assertEquals(1, db.rowCount("war_events"))
    }

    @Test
    fun `adoptKeys 采用备份并保留本机 id 与 externalKey`() = runBlocking {
        seedConflictLocal()
        val content = conflictContent()

        val result = repository.importBackup(content, adoptBackupEventKeys = setOf("EXT-1"))

        assertEquals(1, result.adoptedConflictEvents)
        assertEquals(0, result.insertedEvents)
        assertEquals(1, db.rowCount("war_events"))
        val adopted = requireNotNull(db.warEventDao().getById("local-1"))
        assertEquals("id 沿用原本机 id", "local-1", adopted.id)
        assertEquals("externalKey 创建后永不修改", "EXT-1", adopted.externalKey)
        assertEquals("业务字段替换为备份内容", "0260399", adopted.name)
        assertEquals(BackupTestSupport.FIXED_NOW, adopted.importedAt)
    }

    @Test
    fun `预览统计新增相同冲突与新成员在册且只读`() = runBlocking {
        val sameEvent = TestData.warEvent(id = "same-event", createdAt = TestData.MARCH_2026_START)
        eventRepository.saveWarEvent(sameEvent, emptyList())
        val conflictEvent = TestData.warEvent(id = "conflict-event", createdAt = TestData.MARCH_2026_MID)
            .copy(externalKey = "CONFLICT-EXT")
        eventRepository.saveWarEvent(conflictEvent, emptyList())
        val content = BackupContent(
            events = listOf(
                BackupTestSupport.backupEvent(eventKey = "same-event"),
                BackupTestSupport.backupEvent(
                    eventKey = "CONFLICT-EXT",
                    eventName = "0260399",
                    createdAt = TestData.MARCH_2026_MID,
                ),
                BackupTestSupport.backupEvent(
                    eventKey = "NEW-EXT",
                    eventName = "0260302",
                    createdAt = TestData.MARCH_2026_START + 5000L,
                ),
            ),
            members = listOf(
                BackupTestSupport.backupMember(eventKey = "NEW-EXT", memberKey = "NEW-KEY", playerName = "新人"),
            ),
            roster = listOf(
                BackupTestSupport.backupRoster(
                    nickname = "新人",
                    memberKey = "NEW-KEY",
                    sortOrder = 1024,
                ),
            ),
            meta = BackupMeta(counts = BackupCounts(events = 9, members = 9, roster = 9)),
        )

        val preview = repository.previewImport(content)

        assertEquals(1, preview.newEventCount)
        assertEquals(1, preview.sameEventCount)
        assertEquals(1, preview.conflicts.size)
        assertEquals(1, preview.newMemberCount)
        assertEquals(1, preview.newRosterEntryCount)
        assertTrue(
            "meta counts 不一致必须给 warning",
            preview.warnings.any { it.contains("不一致") },
        )
        // 只读：预览不得写库。
        assertEquals(2, db.rowCount("war_events"))
        assertEquals(0, db.rowCount("members"))
        assertEquals(0, db.rowCount("roster_entries"))
    }

    @Test
    fun `本机独有场次不受导入影响`() = runBlocking {
        val localOnly = TestData.warEvent(id = "LOCAL-ONLY", createdAt = TestData.MARCH_2026_START)
        eventRepository.saveWarEvent(localOnly, emptyList())
        val content = BackupContent(
            events = listOf(
                BackupTestSupport.backupEvent(
                    eventKey = "NEW-ONLY",
                    eventName = "0260302",
                    createdAt = TestData.MARCH_2026_MID,
                ),
            ),
            members = emptyList(),
            roster = emptyList(),
        )

        val result = repository.importBackup(content)

        assertEquals(1, result.insertedEvents)
        assertEquals(2, db.rowCount("war_events"))
        val untouched = requireNotNull(db.warEventDao().getById("LOCAL-ONLY"))
        assertEquals("LOCAL-ONLY", untouched.externalKey)
        assertEquals(TestData.MARCH_2026_START, untouched.createdAt)
    }

    private suspend fun seedConflictLocal() {
        val localEvent = TestData.warEvent(id = "local-1").copy(externalKey = "EXT-1")
        eventRepository.saveWarEvent(localEvent, emptyList())
    }

    private fun conflictContent(): BackupContent = BackupContent(
        events = listOf(
            BackupTestSupport.backupEvent(
                eventKey = "EXT-1",
                eventName = "0260399",
            ),
        ),
        members = emptyList(),
        roster = emptyList(),
    )
}