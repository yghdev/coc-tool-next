package com.cocwar.next.feature.update

import com.cocwar.next.domain.repository.UpdateCheckResult
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.repository.UpdateRepository
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateManifest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 更新仓库的测试替身：只记录调用、返回预设结论，
 * 不联网、不落盘、不碰系统安装器。
 */
class FakeUpdateRepository(
    var checkResult: UpdateCheckResult = UpdateCheckResult.UpToDate,
) : UpdateRepository {

    var checkCount = 0
    var lastCheckedChannel: UpdateChannel? = null
    var installCount = 0
    var cancelCount = 0
    var pendingInstallCount = 0
    var clearedCount = 0
    var resetCount = 0

    var nextInstallState: UpdateInstallState = UpdateInstallState.HandedToInstaller

    private val _state = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: Flow<UpdateInstallState> = _state

    override suspend fun check(channel: UpdateChannel): UpdateCheckResult {
        checkCount++
        lastCheckedChannel = channel
        return checkResult
    }

    /** 让测试直接推进下载状态（真实实现由下载线程写入）。 */
    fun emitInstallState(state: UpdateInstallState) {
        _state.value = state
    }

    override suspend fun downloadAndInstall(manifest: UpdateManifest): UpdateInstallState {
        installCount++
        _state.value = nextInstallState
        return nextInstallState
    }

    override suspend fun installPending(): UpdateInstallState {
        pendingInstallCount++
        _state.value = nextInstallState
        return nextInstallState
    }

    override fun cancel() {
        cancelCount++
    }

    override fun resetInstallState() {
        resetCount++
        _state.value = UpdateInstallState.Idle
    }

    override suspend fun clearCachedApk() {
        clearedCount++
    }

    companion object {
        val MANIFEST = UpdateManifest(
            versionCode = Int.MAX_VALUE,
            versionName = "9.9.9",
            publishedAt = null,
            notes = null,
            notesUrl = null,
            apkUrl = "https://example.com/zhanbu.apk",
            sizeBytes = 1024L,
            sha256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786",
        )
    }
}
