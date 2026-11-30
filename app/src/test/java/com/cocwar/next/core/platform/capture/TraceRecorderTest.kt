package com.cocwar.next.core.platform.capture

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import cococr.TraceRow
import com.cocwar.next.domain.model.RecognitionTrace
import com.cocwar.next.domain.model.RecognitionTraceKind
import com.cocwar.next.domain.repository.RecognitionTraceRepository
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 溯源图落盘链路（PRD FR-7.7 / RL-17）。
 *
 * 覆盖三件事：
 * 1. 长图真的写到 `filesDir/traces/`，文件名带批次 id、扩展名是 .jpg；
 * 2. 宽度被压到 [TraceEncoder.MAX_WIDTH] 以内，字节数被记录；
 * 3. 记录里的 rowCount 等于实际上传行数——这是「源可查」的核心数字。
 */
@RunWith(AndroidJUnit4::class)
class TraceRecorderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `上传行拼成长图并落库`() = runBlocking {
        val store = AndroidTraceStore(context)
        val repository = RecordingRepository()
        val recorder = TraceRecorder(repository, store)
        // 12 行 × 130px 高，模拟一场部落战的实际上传集合。
        val rows = (1..12).map { rank ->
            TraceRow(
                image = SolidImage(width = 1516, height = 130, color = 0xFF000000.toInt() or rank),
                rank = rank,
                name = "P" + rank,
                source = "shot_01.png",
            )
        }

        val trace = recorder.record("batch-test-1", RecognitionTraceKind.WAR, rows)

        assertNotNull("溯源图必须生成", trace)
        assertEquals(12, trace!!.rowCount)
        assertEquals(RecognitionTraceKind.WAR, trace.kind)
        assertEquals("batch-test-1", trace.batchId)
        assertTrue("文件名必须带批次 id", trace.fileName.contains("batch-test-1"))
        assertTrue("必须是 jpg", trace.fileName.endsWith(".jpg"))
        assertTrue("宽度必须压到 1080 以内", trace.width <= TraceEncoder.MAX_WIDTH)
        assertTrue("字节数必须为正", trace.bytes > 0)
        val file = File(store.directory(), trace.fileName)
        assertTrue("文件必须真实存在", file.isFile)
        assertEquals(trace.bytes, file.length())
        assertEquals("记录必须落库", 1, repository.saved.size)
    }

    @Test
    fun `无批次或无行时不生成`() = runBlocking {
        val recorder = TraceRecorder(RecordingRepository(), AndroidTraceStore(context))
        val rows = listOf(TraceRow(SolidImage(100, 130, 0xFF112233.toInt()), 1, "P1", "f"))
        assertEquals(null, recorder.record(null, RecognitionTraceKind.WAR, rows))
        assertEquals(null, recorder.record("b", RecognitionTraceKind.WAR, emptyList()))
    }

    @Test
    fun `同批次重复识别覆盖同一个文件`() = runBlocking {
        val store = AndroidTraceStore(context)
        val recorder = TraceRecorder(RecordingRepository(), store)
        val rows = listOf(TraceRow(SolidImage(200, 130, 0xFF445566.toInt()), 1, "P1", "f"))
        val first = recorder.record("batch-same", RecognitionTraceKind.ROSTER, rows)!!
        val second = recorder.record("batch-same", RecognitionTraceKind.ROSTER, rows)!!
        assertEquals("同批次必须复用同一个文件名", first.fileName, second.fileName)
        assertEquals(1, store.directory().listFiles { f -> f.name.contains("batch-same") }!!.size)
    }

    /** 纯色测试图：不依赖真实截图，保证测试可在 CI 跑。 */
    private class SolidImage(
        override val width: Int,
        override val height: Int,
        private val color: Int,
    ) : cococr.RgbImage {
        override fun pixel(x: Int, y: Int): Int = color
        override fun crop(x0: Int, y0: Int, x1: Int, y1: Int): cococr.RgbImage =
            SolidImage((x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1), color)
    }

    private class RecordingRepository : RecognitionTraceRepository {
        val saved = mutableListOf<RecognitionTrace>()
        override suspend fun record(trace: RecognitionTrace) { saved += trace }
        override suspend fun getByBatch(batchId: String): RecognitionTrace? = null
        override suspend fun getByEvent(eventId: String): RecognitionTrace? = null
        override suspend fun get(traceId: String): RecognitionTrace? = null
        override suspend fun bindEvent(batchId: String, eventId: String) = Unit
        override suspend fun deleteByEvent(eventId: String) = Unit
        override suspend fun deleteByBatch(batchId: String) = Unit
        override fun filePathOf(trace: RecognitionTrace): String? = null
        override fun observeTraceBatchId(eventId: String): Flow<String?> = flowOf(null)
        override fun observeTotalBytes(): Flow<Long> = flowOf(0L)
    }
}
