package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import com.cocwar.next.support.FakeTraceStore

/**
 * 截图批次 → 「第 N 场」查询测试（阶段3A，PRD 4.3 取号顺序 / 6.10 固定 UTC+8 自然月）。
 *
 * 口径：场次号 = 同一东八区自然月 + 同一类型内的自然序号（`createdAt` 升序，1-based）。
 * 期望值全部由这两个 PRD 规则推出，不来自任何历史实现。
 */
@RunWith(AndroidJUnit4::class)
class WarEventImportedBatchesTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: WarEventRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = WarEventRepositoryImpl(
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
    fun `批次对应同月同类型内的自然序号`() = runBlocking {
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "war-march-1",
                createdAt = TestData.MARCH_2026_START,
                sourceBatchId = "batch-1",
            ),
        )
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "war-march-2",
                createdAt = TestData.MARCH_2026_MID,
                sourceBatchId = "batch-2",
            ),
        )
        // 同月不同天，但类型是联赛：序号独立计数（列表按类型互斥筛选，PRD FR-2.1）。
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "league-march-1",
                name = "1260301",
                type = "league",
                round = 1,
                createdAt = TestData.MARCH_2026_START + 3_600_000L,
                sourceBatchId = "batch-3",
            ),
        )

        assertEquals(
            mapOf("batch-1" to 1, "batch-2" to 2, "batch-3" to 1),
            repository.importedBatches(),
        )
    }

    @Test
    fun `没有批次的历史场次仍占用序号`() = runBlocking {
        db.warEventDao().insert(
            TestEntities.warEvent(id = "war-plain", createdAt = TestData.MARCH_2026_START),
        )
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "war-batch",
                createdAt = TestData.MARCH_2026_MID,
                sourceBatchId = "batch-later",
            ),
        )

        assertEquals(mapOf("batch-later" to 2), repository.importedBatches())
    }

    @Test
    fun `跨月重新从 1 开始计数`() = runBlocking {
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "war-feb",
                createdAt = TestData.FEBRUARY_2026_START,
                sourceBatchId = "batch-feb",
            ),
        )
        db.warEventDao().insert(
            TestEntities.warEvent(
                id = "war-march",
                createdAt = TestData.MARCH_2026_START,
                sourceBatchId = "batch-march",
            ),
        )

        assertEquals(
            mapOf("batch-feb" to 1, "batch-march" to 1),
            repository.importedBatches(),
        )
    }

    @Test
    fun `没有批次时返回空映射`() = runBlocking {
        db.warEventDao().insert(TestEntities.warEvent(id = "war-plain"))

        assertEquals(emptyMap<String, Int>(), repository.importedBatches())
    }

    @Test
    fun `批次字段经仓储写入与读出保持一致`() = runBlocking {
        repository.saveWarEvent(
            TestData.warEvent(id = "evt-batch", createdAt = TestData.MARCH_2026_START)
                .copy(sourceBatchId = "batch-roundtrip"),
            emptyList(),
        )
        assertEquals(
            "batch-roundtrip",
            repository.getByExternalKey("evt-batch")?.sourceBatchId,
        )
        assertEquals(mapOf("batch-roundtrip" to 1), repository.importedBatches())

        repository.saveWarEvent(
            TestData.warEvent(id = "evt-plain", createdAt = TestData.MARCH_2026_MID),
            emptyList(),
        )
        assertNull(
            "没有批次的场次读回必须是 null",
            repository.getByExternalKey("evt-plain")?.sourceBatchId,
        )
    }
}