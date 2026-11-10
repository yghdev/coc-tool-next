package com.cocwar.next.core.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 最近导出记录持久化测试（PRD FR-8.1）。
 *
 * 用临时文件构造真实的 Preferences DataStore，验证「写入后 Flow 能读到」；
 * 这些值属于界面/诊断偏好、不进备份（PRD 7.8）。
 *
 * 跑在 Robolectric sdk=35 上：DataStore 按 `SDK_INT >= 26` 才用 NIO 原子移动，
 * 纯 JVM 单测里 SDK_INT=0 会走 legacy `renameTo`，既不是真机路径，Windows 上还会失败。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class BackupStateStoreTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var dataStore: DataStore<Preferences>
    private lateinit var backupStateStore: BackupStateStore

    @Before
    fun setUp() {
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("datastore"), "settings.preferences_pb")
        dataStore = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
        backupStateStore = BackupStateStore(dataStore)
    }

    @After
    fun tearDown() {
        // 取消 DataStore 内部协程后临时目录才能被删除。
        scope.cancel()
    }

    @Test
    fun `defaults to null when nothing has been exported`() = runTest {
        val state = backupStateStore.state.first()

        assertNull(state.lastExportAt)
        assertNull(state.lastExportHash)
    }

    @Test
    fun `records export time and logical hash`() = runTest {
        backupStateStore.recordExport(exportedAt = 1_800_000_000_000L, logicalHash = "abc123")

        val state = backupStateStore.state.first()
        assertEquals(1_800_000_000_000L, state.lastExportAt)
        assertEquals("abc123", state.lastExportHash)
    }

    @Test
    fun `later export overwrites the previous record`() = runTest {
        backupStateStore.recordExport(exportedAt = 1_700_000_000_000L, logicalHash = "old")
        backupStateStore.recordExport(exportedAt = 1_800_000_000_000L, logicalHash = "new")

        val state = backupStateStore.state.first()
        assertEquals(1_800_000_000_000L, state.lastExportAt)
        assertEquals("new", state.lastExportHash)
    }
}
