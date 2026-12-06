package com.cocwar.next.feature.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.cocwar.next.BuildConfig
import com.cocwar.next.core.datastore.SettingsDataStore
import com.cocwar.next.core.platform.update.ApkInstaller
import com.cocwar.next.domain.di.DefaultDispatcher
import com.cocwar.next.domain.repository.UpdateCheckFailure
import com.cocwar.next.domain.repository.UpdateCheckResult
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.repository.UpdateRepository
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateDecision
import com.cocwar.next.domain.update.UpdateDecider
import com.cocwar.next.domain.update.UpdateTrigger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用内更新的状态机（PRD FR-13）。
 *
 * 分工：
 * - 「算不算新版本、要不要弹窗」交给纯函数 [UpdateDecider]，这里不写比较；
 * - 状态只有一处：[UpdateUiState]，版本行 / 弹窗 / 进度都从它派生；
 * - 自动检查每个进程最多一次（[autoCheckDone]），不轮询、不起定时任务。
 *
 * 本类挂在 Activity 级作用域（在导航壳之外取 hiltViewModel），
 * 因此离开设置页后「已发现新版本」的状态不会丢。
 */
@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val repository: UpdateRepository,
    private val settingsDataStore: SettingsDataStore,
    private val apkInstaller: ApkInstaller,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val currentVersionCode: Int = BuildConfig.VERSION_CODE

    /**
     * 安装包自带的渠道（FR-13.6）：预览版默认收预览版更新，正式版只收正式版。
     *
     * 只在用户从没选过渠道时生效——「跟随安装包」本身就是默认值，不需要写进偏好。
     */
    private val installedChannel: UpdateChannel =
        UpdateChannel.defaultFor(BuildConfig.VERSION_NAME)

    private var skippedVersionCode: Int? = null
    private var autoCheckDone = false

    /**
     * 自动检查必须等偏好读完再跑。
     *
     * 冷启动时 ViewModel 一创建就会触发自动检查，而 DataStore 的首个值还是异步的：
     * 不等这一刻，用户选了「稳定版」也会先按默认渠道查一次，甚至绕过刚点过的「跳过」。
     */
    private val preferencesReady = CompletableDeferred<Unit>()

    /** 同一时间只保留一次检查；切渠道时旧请求必须作废，否则旧渠道的结果会盖掉新渠道。 */
    private var checkJob: Job? = null

    private val _uiState = MutableStateFlow(
        UpdateUiState(
            installedVersionName = BuildConfig.VERSION_NAME,
            channel = installedChannel,
        ),
    )
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // 两个偏好一起等：「跳过」决定弹不弹，渠道决定查哪份清单，缺一个都不能开始。
            combine(
                settingsDataStore.updateChannel,
                settingsDataStore.updateSkippedVersionCode,
            ) { chosen, skipped -> chosen to skipped }.collect { (chosen, skipped) ->
                skippedVersionCode = skipped
                _uiState.value = _uiState.value.copy(
                    channel = chosen ?: installedChannel,
                    channelIsDefault = chosen == null,
                )
                preferencesReady.complete(Unit)
            }
        }
        viewModelScope.launch {
            repository.installState.collect { install ->
                val busy = install !is UpdateInstallState.Idle
                _uiState.value = _uiState.value.copy(
                    installState = install,
                    // 下载中/已交付时弹窗必须可见：用户可能旋屏或从授权页回来。
                    promptVisible = _uiState.value.promptVisible || busy,
                )
            }
        }
    }

    /** 冷启动自动检查一次（PRD FR-13.1）：让着「跳过此版本」，失败不打扰。 */
    fun autoCheckOnce() {
        if (autoCheckDone) return
        autoCheckDone = true
        check(UpdateTrigger.AUTO)
    }

    /** 设置页手动检查：永远给结论，跳过的版本也照常提示。 */
    fun manualCheck() {
        if (_uiState.value.rowStatus == UpdateRowStatus.CHECKING) return
        check(UpdateTrigger.MANUAL)
    }

    private fun check(trigger: UpdateTrigger) {
        checkJob?.cancel()
        _uiState.value = _uiState.value.copy(rowStatus = UpdateRowStatus.CHECKING, failure = null)
        checkJob = viewModelScope.launch {
            // 手动检查也一样：偏好没读完就开始，会按默认渠道查、也会绕过「跳过」。
            preferencesReady.await()
            val channel = _uiState.value.channel
            val result = withContext(defaultDispatcher) { repository.check(channel) }
            // 切渠道会取消旧任务；这里再守一道，避免旧渠道的结果落到新渠道的状态上。
            if (_uiState.value.channel != channel) return@launch
            val now = System.currentTimeMillis()
            when (result) {
                is UpdateCheckResult.UpToDate -> _uiState.value = _uiState.value.copy(
                    rowStatus = UpdateRowStatus.LATEST,
                    manifest = null,
                    skipped = false,
                    lastCheckedAt = now,
                    promptVisible = false,
                    failure = null,
                )

                is UpdateCheckResult.Failed -> _uiState.value = _uiState.value.copy(
                    rowStatus = if (result.reason == UpdateCheckFailure.NO_RELEASE) {
                        UpdateRowStatus.NO_RELEASE
                    } else {
                        UpdateRowStatus.FAILED
                    },
                    manifest = null,
                    skipped = false,
                    lastCheckedAt = now,
                    promptVisible = false,
                    failure = result.reason,
                )

                is UpdateCheckResult.Available -> {
                    val decision = UpdateDecider.decide(
                        manifest = result.manifest,
                        currentVersionCode = currentVersionCode,
                        skippedVersionCode = skippedVersionCode,
                        trigger = trigger,
                    )
                    _uiState.value = when (decision) {
                        UpdateDecision.UpToDate -> _uiState.value.copy(
                            rowStatus = UpdateRowStatus.LATEST,
                            manifest = null,
                            skipped = false,
                            lastCheckedAt = now,
                            promptVisible = false,
                        )

                        // 自动检查遇到「跳过」的版本：静默记住，不弹窗。
                        UpdateDecision.Skipped -> _uiState.value.copy(
                            rowStatus = UpdateRowStatus.AVAILABLE,
                            manifest = result.manifest,
                            skipped = true,
                            lastCheckedAt = now,
                            promptVisible = false,
                        )

                        is UpdateDecision.Available -> _uiState.value.copy(
                            rowStatus = UpdateRowStatus.AVAILABLE,
                            manifest = result.manifest,
                            skipped = false,
                            lastCheckedAt = now,
                            promptVisible = true,
                        )
                    }
                }
            }
        }
    }

    /** 点「立即更新」：下载 → 校验 → 交给系统安装器。 */
    fun install() {
        val manifest = _uiState.value.manifest ?: return
        // 连点两下不能起两条下载：两条流会同时写同一个缓存文件。
        val install = _uiState.value.installState
        if (install is UpdateInstallState.Downloading ||
            install is UpdateInstallState.Verifying ||
            install is UpdateInstallState.HandedToInstaller
        ) {
            return
        }
        _uiState.value = _uiState.value.copy(promptVisible = true)
        viewModelScope.launch { repository.downloadAndInstall(manifest) }
    }

    fun cancelDownload() {
        repository.cancel()
    }

    /** 授权页回来后点「继续安装」：复用已校验的包，不重新下载。 */
    fun continueInstall() {
        viewModelScope.launch { repository.installPending() }
    }

    /**
     * 从系统界面回到 App 时调用（FR-13.3）。
     *
     * - 等待授权：复用已校验的包继续安装；权限还没开就保持原状态，不循环弹窗。
     * - 已交给安装器：系统没有回调，用户可能取消了安装；复位成 Idle，允许重新检查 / 下载。
     */
    fun retryPendingInstall() {
        when (val install = _uiState.value.installState) {
            is UpdateInstallState.Failed -> {
                if (install.reason == UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION) {
                    continueInstall()
                }
            }

            is UpdateInstallState.HandedToInstaller -> resetAfterInstaller()
            else -> Unit
        }
    }

    /** 打开系统的「安装未知应用」授权页（App 无权替用户开）。 */
    fun openInstallPermission() {
        apkInstaller.openInstallPermissionSettings()
    }

    /** 安装器拉不起来时的兜底：交给系统浏览器（PRD 8.5 外跳口径，App 不建立连接）。 */
    fun openInBrowser() {
        val manifest = _uiState.value.manifest ?: return
        apkInstaller.openInBrowser(manifest.notesUrl ?: manifest.apkUrl)
    }

    /** 看完整更新日志：同样是浏览器外跳。 */
    fun openReleaseNotes() {
        val url = _uiState.value.manifest?.notesUrl ?: return
        apkInstaller.openInBrowser(url)
    }

    /** 「稍后」：只关弹窗，版本行仍是「发现新版本」。 */
    fun dismissPrompt() {
        if (_uiState.value.installState is UpdateInstallState.HandedToInstaller) {
            resetAfterInstaller()
        } else {
            _uiState.value = _uiState.value.copy(promptVisible = false)
        }
    }

    /** 关掉「已交给安装器」并复位，避免用户取消系统安装后卡在不可操作的状态。 */
    private fun resetAfterInstaller() {
        repository.resetInstallState()
        _uiState.value = _uiState.value.copy(
            installState = UpdateInstallState.Idle,
            promptVisible = false,
        )
    }

    /**
     * 切换更新渠道（FR-13.6）。
     *
     * 换渠道等于换了一份清单，所以**旧的「发现新版本」不再作数**：先清状态，写偏好，
     * 再立刻按新渠道查一次——用户刚点完就应该看到结论，而不是等下一次冷启动。
     *
     * 下载/校验途中不允许切换：那会把「下到一半的包」和「新渠道的清单」混在一起。
     */
    fun setChannel(channel: UpdateChannel) {
        if (_uiState.value.channel == channel) return
        if (!_uiState.value.canSwitchChannel) return
        val hadInstallResult = _uiState.value.installState !is UpdateInstallState.Idle
        _uiState.value = _uiState.value.copy(
            channel = channel,
            channelIsDefault = false,
            rowStatus = UpdateRowStatus.IDLE,
            manifest = null,
            skipped = false,
            lastCheckedAt = null,
            promptVisible = false,
            installState = UpdateInstallState.Idle,
            failure = null,
        )
        if (hadInstallResult) repository.resetInstallState()
        viewModelScope.launch {
            settingsDataStore.setUpdateChannel(channel)
            check(UpdateTrigger.MANUAL)
        }
    }

    /** 「跳过此版本」：写偏好，之后自动检查不再打扰，手动检查仍可见。 */
    fun skipVersion() {
        val code = _uiState.value.manifest?.versionCode ?: return
        _uiState.value = _uiState.value.copy(promptVisible = false, skipped = true)
        viewModelScope.launch { settingsDataStore.skipUpdateVersion(code) }
    }

    /** 安装包只放缓存：启动时清一次遗留文件（安装成功时进程已被系统杀掉）。 */
    fun clearStaleApk() {
        viewModelScope.launch { repository.clearCachedApk() }
    }
}
