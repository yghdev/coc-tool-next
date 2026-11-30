package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.RecognitionTraceEntity
import com.cocwar.next.data.repository.WarEventRepositoryImpl
import com.cocwar.next.support.FakeTraceStore
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 删除战报时溯源图连文件一起删（PRD FR-7.7 v3.9）。
 *
 * 旧口径是「只解绑不删文件」，真机验证后按用户要求收紧：
 * 单人小工具里删战报即代表这场的核对需求结束，留着长图只白占空间。
 */
@RunWith(AndroidJUnit4::class)
class RecognitionTraceDeleteTest {

    private lateinit var db: WarToolDatabase
    private lateinit var store: FakeTraceStore
    private lateinit var repository: WarEventRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        store = FakeTraceStore()
        repository = WarEventRepositoryImpl(
            database = db,
            warEventDao = db.warEventDao(),
            warMemberDao = db.warMemberDao(),
            attackDao = db.attackDao(),
            memberDao = db.memberDao(),
            traceDao = db.recognitionTraceDao(),
            store = store,
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private suspend fun seedEvent(): String {
        val memberId = db.insertMember(TestData.member(canonicalName = "余味", key = "key-yuwei"))
        val event = TestData.warEvent(id = "trace-del-1")
        db.insertEvent(event)
        db.insertWarMember(TestData.warMember(eventId = event.id, memberId = memberId, rank = 1))
        return event.id
    }

    private suspend fun seedTrace(eventId: String) {
        db.recognitionTraceDao().upsert(
            RecognitionTraceEntity(
                traceId = "trace-1",
                batchId = "batch-1",
                kind = "war",
                fileName = "war_batch-1.jpg",
                rowCount = 35,
                width = 1080,
                height = 3237,
                bytes = 651037,
                createdAt = 1L,
                eventId = eventId,
            ),
        )
    }

    @Test
    fun deletingEventRemovesTraceRowAndFile() = runTest {
        val eventId = seedEvent()
        seedTrace(eventId)

        repository.deleteEvent(eventId)

        assertEquals("删战报后溯源索引行必须消失", 0, db.recognitionTraceDao().countByEvent(eventId))
        assertTrue("删战报后长图文件必须被删除", store.deleted.contains("war_batch-1.jpg"))
    }

    @Test
    fun deletingEventWithoutTraceStillWorks() = runTest {
        val eventId = seedEvent()

        repository.deleteEvent(eventId)

        assertEquals(0, db.recognitionTraceDao().countByEvent(eventId))
        assertTrue("没有溯源图时不应触发任何文件删除", store.deleted.isEmpty())
    }
}
