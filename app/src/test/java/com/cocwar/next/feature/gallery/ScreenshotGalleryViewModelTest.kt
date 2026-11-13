package com.cocwar.next.feature.gallery

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.platform.capture.ScreenshotEntry
import com.cocwar.next.core.platform.capture.ScreenshotGallery
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        gallery = FakeGallery()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `init loads entries and clears loading`() = runBlocking {
        gallery.entries += ENTRY_A
        gallery.entries += ENTRY_B

        val state = ScreenshotGalleryViewModel(gallery).state.value

        assertEquals(listOf(ENTRY_A, ENTRY_B), state.entries)
        assertFalse(state.loading)
    }

    @Test
    fun `list failure degrades to empty instead of crashing`() = runBlocking {
        gallery.failList = true

        val state = ScreenshotGalleryViewModel(gallery).state.value

        assertTrue("读盘失败应退化成空列表，不能让图库页崩掉", state.entries.isEmpty())
        assertFalse(state.loading)
    }

    @Test
    fun `delete removes the file and refreshes`() = runBlocking {
        gallery.entries += ENTRY_A
        gallery.entries += ENTRY_B
        val viewModel = ScreenshotGalleryViewModel(gallery)

        viewModel.delete(ENTRY_A.fileName)

        assertEquals(listOf(ENTRY_A.fileName), gallery.deleted)
        assertEquals(listOf(ENTRY_B), viewModel.state.value.entries)
    }

    @Test
    fun `image path rejects illegal file names`() = runBlocking {
        val viewModel = ScreenshotGalleryViewModel(gallery)

        assertEquals("/tmp/shot_1.jpg", viewModel.imagePath("shot_1.jpg"))
        assertNull(viewModel.imagePath("../escape.jpg"))
    }

    @Test
    fun `one scroll capture becomes a single group`() = runBlocking {
        gallery.entries += ScreenshotEntry("shot_900_01.jpg", 1_793_885_520_000L, 1024)
        gallery.entries += ScreenshotEntry("shot_900_02.jpg", 1_793_885_520_000L, 1024)

        val groups = ScreenshotGalleryViewModel(gallery).state.value.groups

        assertEquals(1, groups.size)
        assertEquals(2, groups.first().entries.size)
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

    private companion object {
        val ENTRY_A = ScreenshotEntry("shot_100_01.jpg", 1_793_885_520_000L, 2048)
        val ENTRY_B = ScreenshotEntry("shot_800_01.jpg", 1_793_800_000_000L, 4096)
    }
}
