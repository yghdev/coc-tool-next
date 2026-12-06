package com.cocwar.next.feature.update

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.platform.update.ApkInstaller
import com.cocwar.next.domain.repository.UpdateCheckFailure
import com.cocwar.next.domain.repository.UpdateCheckResult
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.update.UpdateChannel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 更新状态机测试（PRD FR-13、RL-19）。
 *
 * 覆盖四类会真正出错的行为：
 * 1. 自动检查每个进程只跑一次（否则每次进设置页都在联网）；
 * 2. 「跳过此版本」只压住自动检查，手动检查仍给结论；
 * 3. 检查失败给失败态而不是弹窗；
 * 4. 「稍后」只关弹窗，版本行仍是「发现新版本」。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class UpdateViewModelTest {

    @get:Rule
    val temporaryFolder = TemporaryFolder()

    private lateinit var scope: CoroutineScope
    private lateinit var settingsDataStore: SettingsDataStore
    private lateinit var repository: FakeUpdateRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val file = File(temporaryFolder.newFolder("datastore"), "settings.preferences_pb")
        settingsDataStore = SettingsDataStore(
            PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }),
        )
        repository = FakeUpdateRepository()
    }

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `自动检查每个进程只跑一次`() = runBlocking {
        val viewModel = viewModel()

        viewModel.autoCheckOnce()
        viewModel.autoCheckOnce()

        awaitCheckCount(1)
        assertEquals(1, repository.checkCount)
    }

    @Test
    fun `发现新版本时弹窗且版本行给出新版本号`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()

        viewModel.manualCheck()

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.AVAILABLE }
        assertTrue(state.promptVisible)
        assertEquals("9.9.9", state.availableVersionName)
    }

    @Test
    fun `已是最新时不弹窗`() = runBlocking {
        repository.checkResult = UpdateCheckResult.UpToDate
        val viewModel = viewModel()

        viewModel.manualCheck()

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.LATEST }
        assertFalse(state.promptVisible)
    }

    @Test
    fun `检查失败给失败态且不弹窗`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK)
        val viewModel = viewModel()

        viewModel.manualCheck()

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.FAILED }
        assertEquals(UpdateCheckFailure.NETWORK, state.failure)
        assertFalse(state.promptVisible)
    }

    @Test
    fun `检查失败会收起旧的新版本提示`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()
        viewModel.manualCheck()
        awaitState(viewModel) { it.promptVisible }

        repository.checkResult = UpdateCheckResult.Failed(UpdateCheckFailure.NETWORK)
        viewModel.manualCheck()

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.FAILED }
        assertNull(state.manifest)
        assertFalse(state.promptVisible)
    }

    @Test
    fun `稳定版没有清单时给出尚未发布而不是网络失败`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Failed(UpdateCheckFailure.NO_RELEASE)
        val viewModel = viewModel()

        viewModel.manualCheck()

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.NO_RELEASE }
        assertEquals(UpdateCheckFailure.NO_RELEASE, state.failure)
    }

    @Test
    fun `跳过此版本后自动检查静默手动检查仍提示`() = runBlocking {
        settingsDataStore.skipUpdateVersion(FakeUpdateRepository.MANIFEST.versionCode)
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()

        viewModel.autoCheckOnce()
        val skipped = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.AVAILABLE }
        assertFalse(skipped.promptVisible)
        assertTrue(skipped.skipped)

        viewModel.manualCheck()
        val manual = awaitState(viewModel) { it.promptVisible }
        assertTrue("手动检查必须给结论", manual.skipped.not())
    }

    @Test
    fun `稍后只关弹窗版本行仍提示新版本`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()
        viewModel.manualCheck()
        awaitState(viewModel) { it.promptVisible }

        viewModel.dismissPrompt()

        val state = viewModel.uiState.value
        assertFalse(state.promptVisible)
        assertEquals(UpdateRowStatus.AVAILABLE, state.rowStatus)
    }

    @Test
    fun `立即更新走仓库并回填交付状态`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        repository.nextInstallState = UpdateInstallState.HandedToInstaller
        val viewModel = viewModel()
        viewModel.manualCheck()
        awaitState(viewModel) { it.promptVisible }

        viewModel.install()

        assertEquals(1, repository.installCount)
        val state = awaitState(viewModel) { it.installState is UpdateInstallState.HandedToInstaller }
        assertTrue(state.promptVisible)
    }

    @Test
    fun `从授权页回来复用已校验的包`() = runBlocking {
        repository.nextInstallState = UpdateInstallState.HandedToInstaller
        repository.emitInstallState(UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION))
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.Failed }

        viewModel.retryPendingInstall()

        assertEquals(1, repository.pendingInstallCount)
        awaitState(viewModel) { it.installState is UpdateInstallState.HandedToInstaller }
        Unit
    }

    @Test
    fun `已交给安装器后点知道了会复位`() = runBlocking {
        repository.emitInstallState(UpdateInstallState.HandedToInstaller)
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.HandedToInstaller }

        viewModel.dismissPrompt()

        assertEquals(1, repository.resetCount)
        val state = awaitState(viewModel) {
            it.installState is UpdateInstallState.Idle && !it.promptVisible
        }
        assertTrue(!state.promptVisible)
    }

    @Test
    fun `从系统安装器回来会复位而不是卡住`() = runBlocking {
        repository.emitInstallState(UpdateInstallState.HandedToInstaller)
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.HandedToInstaller }

        viewModel.retryPendingInstall()

        assertEquals(1, repository.resetCount)
        val state = awaitState(viewModel) { it.installState is UpdateInstallState.Idle }
        assertTrue(state.installState is UpdateInstallState.Idle)
    }

    @Test
    fun `不是授权等待状态时不重复拉起安装器`() = runBlocking {
        repository.emitInstallState(UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.SHA256))
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.Failed }

        viewModel.retryPendingInstall()

        assertEquals(0, repository.pendingInstallCount)
    }

    @Test
    fun `取消下载转给仓库`() = runBlocking {
        val viewModel = viewModel()

        viewModel.cancelDownload()

        assertEquals(1, repository.cancelCount)
    }

    @Test
    fun `默认渠道跟随预览版安装包`() = runBlocking {
        val viewModel = viewModel()

        val state = awaitState(viewModel) { it.channelIsDefault }
        assertEquals(UpdateChannel.defaultFor(com.cocwar.next.BuildConfig.VERSION_NAME), state.channel)
        assertTrue(state.channelIsDefault)
    }

    @Test
    fun `自动检查等到渠道偏好读完再发起`() = runBlocking {
        // 用户之前明确选了稳定版；自动检查不能先按安装包默认的预览版跑一次。
        settingsDataStore.setUpdateChannel(UpdateChannel.STABLE)
        repository.checkResult = UpdateCheckResult.UpToDate
        val viewModel = viewModel()

        viewModel.autoCheckOnce()

        awaitState(viewModel) { it.rowStatus == UpdateRowStatus.LATEST }
        assertEquals(UpdateChannel.STABLE, repository.lastCheckedChannel)
    }

    @Test
    fun `切换渠道写入偏好并立刻按新渠道检查`() = runBlocking {
        repository.checkResult = UpdateCheckResult.UpToDate
        val viewModel = viewModel()
        awaitState(viewModel) { it.channelIsDefault }

        viewModel.setChannel(UpdateChannel.STABLE)

        val state = awaitState(viewModel) {
            it.channel == UpdateChannel.STABLE && it.rowStatus == UpdateRowStatus.LATEST
        }
        assertFalse(state.channelIsDefault)
        assertEquals(UpdateChannel.STABLE, repository.lastCheckedChannel)
        assertEquals(
            UpdateChannel.STABLE,
            withTimeout(5_000) { settingsDataStore.updateChannel.first { it != null } },
        )
    }

    @Test
    fun `切换渠道会清掉旧渠道的新版本提示`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()
        viewModel.manualCheck()
        awaitState(viewModel) { it.rowStatus == UpdateRowStatus.AVAILABLE }

        repository.checkResult = UpdateCheckResult.UpToDate
        viewModel.setChannel(UpdateChannel.STABLE)

        val state = awaitState(viewModel) { it.rowStatus == UpdateRowStatus.LATEST }
        assertNull(state.manifest)
        assertFalse(state.promptVisible)
    }

    @Test
    fun `下载失败后仍允许切换渠道`() = runBlocking {
        repository.checkResult = UpdateCheckResult.UpToDate
        repository.emitInstallState(UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.SHA256))
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.Failed }

        viewModel.setChannel(UpdateChannel.STABLE)

        val state = awaitState(viewModel) {
            it.channel == UpdateChannel.STABLE && it.rowStatus == UpdateRowStatus.LATEST
        }
        assertEquals(1, repository.resetCount)
        assertTrue(state.installState is UpdateInstallState.Idle)
    }

    @Test
    fun `下载中不允许切换渠道`() = runBlocking {
        repository.emitInstallState(UpdateInstallState.Downloading(1, 2))
        val viewModel = viewModel()
        awaitState(viewModel) { it.installState is UpdateInstallState.Downloading }

        viewModel.setChannel(UpdateChannel.STABLE)

        assertEquals(UpdateChannel.defaultFor(com.cocwar.next.BuildConfig.VERSION_NAME), viewModel.uiState.value.channel)
    }

    /**
     * 这一条用 [runBlocking] 而不是 runTest：DataStore 的写入在真实 IO 线程完成，
     * runTest 的虚拟时间会让 withTimeout 在写入落盘之前就超时。
     */
    @Test
    fun `跳过写入偏好后再次检查不弹窗`() = runBlocking {
        repository.checkResult = UpdateCheckResult.Available(FakeUpdateRepository.MANIFEST)
        val viewModel = viewModel()
        viewModel.manualCheck()
        awaitState(viewModel) { it.rowStatus == UpdateRowStatus.AVAILABLE }

        viewModel.skipVersion()

        // 偏好写入是异步的：等 DataStore 真的落盘再断言，避免读得太早拿到 null。
        val stored = withTimeout(5_000) {
            settingsDataStore.updateSkippedVersionCode.first { it != null }
        }
        assertEquals(FakeUpdateRepository.MANIFEST.versionCode, stored)
        val state = awaitState(viewModel) { it.skipped }
        assertFalse(state.promptVisible)
    }

    /** 等状态流到达某个状态；DataStore / 下载都在真实线程，不能用虚拟时间。 */
    private suspend fun awaitState(
        viewModel: UpdateViewModel,
        predicate: (UpdateUiState) -> Boolean,
    ): UpdateUiState = withTimeout(5_000) { viewModel.uiState.first(predicate) }

    private suspend fun awaitCheckCount(expected: Int) {
        withTimeout(5_000) {
            while (repository.checkCount < expected) delay(10)
        }
    }

    private fun viewModel() = UpdateViewModel(
        repository = repository,
        settingsDataStore = settingsDataStore,
        // 真实安装器：只在需要时才会被调用（本测试不点授权/浏览器），
        // 用 Robolectric 的 Application 构造即可，不引入 mock 依赖。
        apkInstaller = ApkInstaller(ApplicationProvider.getApplicationContext()),
        defaultDispatcher = UnconfinedTestDispatcher(),
    )
}
