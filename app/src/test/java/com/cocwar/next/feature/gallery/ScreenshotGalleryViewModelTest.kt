package com.cocwar.next.feature.gallery

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScreenshotCleanup
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import com.cocwar.next.domain.capture.ScreenshotKind
import com.cocwar.next.domain.capture.ScreenshotRetention
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.ScreenshotBatchInfo
import com.cocwar.next.domain.repository.ScreenshotIndexRepository
import com.cocwar.next.domain.repository.ScreenshotRetentionSettings
import com.cocwar.next.domain.repository.WarEventRepository
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 截图图库 ViewModel（PRD FR-11.5）：加载 / 失败降级 / 删除 / 分组。
 *
 * 用假图库（[ScreenshotGallery] 是接口）：这里只验证 ViewModel 的状态机，
 * 真实文件读写由 ScreenshotGallery 的 Robolectric 测试覆盖。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ScreenshotGalleryViewModelTest {

    private lateinit var gallery: FakeGallery
    private lateinit var cleanup: ScreenshotCleanup

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        gallery = FakeGallery()
        // FR-11.8：清理协作者走真实实现（图库与索引都是替身），
        // 保留期由下面的 viewModel() 注入，默认「从不清理」以免干扰既有用例。
        cleanup = ScreenshotCleanup(gallery, FakeIndexRepository())
    }

    /** 构造 ViewModel；保留期默认 NEVER，避免自动清理干扰既有断言。 */
    private fun viewModel(
        retention: ScreenshotRetention = ScreenshotRetention.NEVER,
        imported: Map<String, Int> = emptyMap(),
    ): ScreenshotGalleryViewModel = ScreenshotGalleryViewModel(
        gallery = gallery,
        indexRepository = FakeIndexRepository(),
        cleanup = cleanup,
        settingsDataStore = FakeSettings(retention),
        warEventRepository = FakeEventRepository(imported),
    )

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init loads entries and clears loading`() = runBlocking {
        gallery.entries += ENTRY_A
        gallery.entries += ENTRY_B

        val state = viewModel().state.value

        assertEquals(listOf(ENTRY_A, ENTRY_B), state.entries)
        assertFalse(state.loading)
    }

    @Test
    fun `list failure degrades to empty instead of crashing`() = runBlocking {
        gallery.failList = true

        val state = viewModel().state.value

        assertTrue("读盘失败应退化成空列表，不能让图库页崩掉", state.entries.isEmpty())
        assertFalse(state.loading)
    }

    @Test
    fun `delete removes the file and refreshes`() = runBlocking {
        gallery.entries += ENTRY_A
        gallery.entries += ENTRY_B
        val viewModel = viewModel()

        viewModel.delete(ENTRY_A.fileName)

        assertEquals(listOf(ENTRY_A.fileName), gallery.deleted)
        assertEquals(listOf(ENTRY_B), viewModel.state.value.entries)
    }

    @Test
    fun `image path rejects illegal file names`() = runBlocking {
        val viewModel = viewModel()

        assertEquals("/tmp/shot_1.jpg", viewModel.imagePath("shot_1.jpg"))
        assertNull(viewModel.imagePath("../escape.jpg"))
    }

    @Test
    fun `one scroll capture becomes a single group`() = runBlocking {
        gallery.entries += ScreenshotEntry("shot_900_01.jpg", 1_793_885_520_000L, 1024)
        gallery.entries += ScreenshotEntry("shot_900_02.jpg", 1_793_885_520_000L, 1024)

        val groups = viewModel().state.value.groups

        assertEquals(1, groups.size)
        assertEquals(2, groups.first().entries.size)
    }

    private class FakeIndexRepository : ScreenshotIndexRepository {
        override fun observeAll() = kotlinx.coroutines.flow.flowOf(emptyList<ScreenshotBatchInfo>())
        override suspend fun get(batchId: String): ScreenshotBatchInfo? = null
        override suspend fun upsert(batch: ScreenshotBatchInfo) = Unit
        override suspend fun updateKind(batchId: String, kind: ScreenshotKind) = Unit
        override suspend fun markRosterUpdated(batchId: String, updatedAt: Long) = Unit
        override suspend fun prune(existingBatchIds: Set<String>) = Unit
    }

    private class FakeGallery : ScreenshotGallery {
        val entries = mutableListOf<ScreenshotEntry>()
        val deleted = mutableListOf<String>()
        var failList = false

        override suspend fun list(): List<ScreenshotEntry> {
            if (failList) throw IOException("图库目录不可读")
            return entries.toList()
        }

        override suspend fun delete(fileName: String) {
            deleted += fileName
            entries.removeAll { it.fileName == fileName }
        }

        override fun absolutePath(fileName: String): String? =
            if (fileName.startsWith("shot_") && !fileName.contains("..")) "/tmp/$fileName" else null

        override fun urisOf(fileNames: List<String>): List<Uri> = emptyList()
    }

    /** 只提供保留期读写；窄接口只有这两个成员。 */
    private class FakeSettings(private val retention: ScreenshotRetention) : ScreenshotRetentionSettings {
        override val screenshotRetention = kotlinx.coroutines.flow.flowOf(retention)
        override suspend fun setScreenshotRetention(retention: ScreenshotRetention) = Unit
    }

    /** 只提供「已导入批次」查询；其余能力在本测试里用不到，一律空实现。 */
    private class FakeEventRepository(
        private val imported: Map<String, Int>,
    ) : WarEventRepository {
        override suspend fun importedBatches(): Map<String, Int> = imported

        override fun observeEvents() = flowOf(emptyList<WarEvent>())
        override fun observeEventsInMonth(year: Int, month: Int) = flowOf(emptyList<WarEvent>())
        override fun observeEventCount() = flowOf(0)
        override fun observeEventDetail(eventId: String) = flowOf<WarEventDetail?>(null)
        override suspend fun getByExternalKey(externalKey: String): WarEvent? = null
        override fun observeEventsByTypeAndMonth(type: WarType, year: Int, month: Int) =
            flowOf(emptyList<WarEvent>())
        override fun observeEventDetailsByTypeAndMonth(type: WarType, year: Int, month: Int) =
            flowOf(emptyList<WarEventDetail>())
        override suspend fun saveWarEvent(event: WarEvent, warMembers: List<WarMemberWithAttacks>) = Unit
        override suspend fun deleteEvent(eventId: String) = Unit
        override suspend fun getEventDetail(eventId: String): WarEventDetail? = null
        override suspend fun renameEvent(eventId: String, newName: String) = Unit
        override suspend fun updateEventDate(eventId: String, createdAt: Long) = Unit
        override suspend fun updateAttack(attackId: Long, destruction: Int, opponentRank: Int?) = Unit
        override suspend fun renameWarMember(warMemberId: Long, newPlayerName: String) = Unit
        override suspend fun updateWarMemberIdentity(
            warMemberId: Long,
            targetMemberId: Long,
            linkStatus: LinkStatus,
        ) = Unit
        override suspend fun restoreEvent(detail: WarEventDetail) = Unit
    }

    private companion object {
        val ENTRY_A = ScreenshotEntry("shot_100_01.jpg", 1_793_885_520_000L, 2048)
        val ENTRY_B = ScreenshotEntry("shot_800_01.jpg", 1_793_800_000_000L, 4096)
    }
}