package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.data.repository.WarImportRepositoryImpl
import com.cocwar.next.domain.repository.DuplicateSourceBatchException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 截图批次落库测试（阶段3B，PRD FR-1.6 原子写入 / 8.2 事务回滚）。
 *
 * 锁两件事：
 * 1. 批次随同一事务写进 `war_events`，`importedBatches()` 能查到它并给出「第 N 场」；
 * 2. 同一批次第二次导入必须整体回滚——不能多一场战报，也不能留下半截成员 / 进攻 / 在册数据，
 *    并且对外表现为 [DuplicateSourceBatchException]（界面据此说一句人话）。
 */
@RunWith(AndroidJUnit4::class)
class WarImportBatchTest {

    private lateinit var db: WarToolDatabase
    private lateinit var importRepository: WarImportRepositoryImpl
    private lateinit var eventRepository: WarEventRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        importRepository = WarImportRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),
            rosterDao = db.rosterDao(),
        )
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
    }

    @Test
    fun `带批次导入后 importedBatches 能查到该批次`() = runBlocking {
        val result = importRepository.commitImport(
            ImportTestData.request(
                rows = listOf(ImportTestData.row(rank = 1, rawName = "余味")),
                sourceBatchId = "batch-1",
            ),
        )

        assertEquals("batch-1", db.warEventDao().getById(result.eventId)!!.sourceBatchId)
        assertEquals(mapOf("batch-1" to 1), eventRepository.importedBatches())
    }

    @Test
    fun `不同批次各自落一场且场次号按同月同类递增`() = runBlocking {
        importRepository.commitImport(
            ImportTestData.request(
                rows = listOf(ImportTestData.row(rank = 1, rawName = "甲")),
                sourceBatchId = "batch-1",
            ),
        )
        importRepository.commitImport(
            ImportTestData.request(
                rows = listOf(ImportTestData.row(rank = 1, rawName = "乙")),
                createdAt = TestData.MARCH_2026_MID,
                sourceBatchId = "batch-2",
            ),
        )

        assertEquals(mapOf("batch-1" to 1, "batch-2" to 2), eventRepository.importedBatches())
    }

    @Test
    fun `同一批次第二次导入被拒绝且不留半截数据`() = runBlocking {
        importRepository.commitImport(
            ImportTestData.request(
                rows = listOf(ImportTestData.row(rank = 1, rawName = "余味")),
                sourceBatchId = "batch-1",
            ),
        )
        val before = tableCounts()

        val failure = runCatching {
            importRepository.commitImport(
                ImportTestData.request(
                    rows = listOf(
                        ImportTestData.row(rank = 1, rawName = "阿强"),
                        ImportTestData.row(rank = 2, rawName = "小花"),
                    ),
                    createdAt = TestData.MARCH_2026_MID,
                    sourceBatchId = "batch-1",
                ),
            )
        }.exceptionOrNull()

        assertTrue(
            "同一批次必须被拒绝，实际：${failure ?: "保存成功"}",
            failure is DuplicateSourceBatchException,
        )
        val duplicate = failure as DuplicateSourceBatchException
        assertEquals("提示要带已导入那场的战报名", "0260301", duplicate.eventName)
        assertEquals("提示要带已导入那场的场次号", 1, duplicate.ordinal ?: -1)
        assertEquals("库里只能有一场", 1, db.rowCount("war_events"))
        assertEquals("第二次导入的成员/进攻/在册必须整体回滚", before, tableCounts())
    }

    /** 五张业务表的行数：任何一张多了都说明事务没整体回滚。 */
    private fun tableCounts(): List<Int> = listOf(
        db.rowCount("war_events"),
        db.rowCount("war_members"),
        db.rowCount("attacks"),
        db.rowCount("members"),
        db.rowCount("roster_entries"),
    )
}