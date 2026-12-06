package com.cocwar.next.data.repository

import android.content.Context
import com.cocwar.next.BuildConfig
import com.cocwar.next.core.platform.update.ApkInstaller
import com.cocwar.next.core.platform.update.DownloadCancelledException
import com.cocwar.next.core.platform.update.HttpStatusException
import com.cocwar.next.core.platform.update.HttpUpdateClient
import com.cocwar.next.domain.repository.UpdateCheckFailure
import com.cocwar.next.domain.repository.UpdateCheckResult
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.repository.UpdateRepository
import com.cocwar.next.domain.repository.toInstallFailure
import com.cocwar.next.domain.update.ApkVerification
import com.cocwar.next.domain.update.UpdateApkVerifier
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateManifest
import com.cocwar.next.domain.update.UpdateManifestUrls
import com.cocwar.next.domain.update.UpdateManifestCodec
import com.cocwar.next.domain.update.UpdateManifestResult
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 应用内更新的 Android 实现（PRD FR-13）。
 *
 * 分工：网络与安装器在 `core/platform/update`，版本判定与校验在 `domain/update`（纯函数），
 * 本类只负责把它们串成一条有状态的流程，并把进度发布出去。
 *
 * 三条纪律：
 * 1. 下载只发生在用户点「立即更新」之后（`downloadAndInstall` 不会被任何自动流程调用）；
 * 2. 校验不过就删包，**绝不把没校验的 APK 交给安装器**；
 * 3. 装包由系统安装器完成，App 只在用户从授权页回来后重试同一次交付。
 */
@Singleton
class AndroidUpdateRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val installer: ApkInstaller,
) : UpdateRepository {

    private val client = HttpUpdateClient()
    private val _installState = MutableStateFlow<UpdateInstallState>(UpdateInstallState.Idle)
    override val installState: Flow<UpdateInstallState> = _installState.asStateFlow()

    /** 下载开关：取消后立即为 true，下一次下载前重置。 */
    private val cancelled = AtomicBoolean(false)

    /** 已下载且校验通过的安装包；授权页回来后直接复用它，不再下一遍。 */
    private var pendingApk: File? = null

    override suspend fun check(channel: UpdateChannel): UpdateCheckResult = withContext(Dispatchers.IO) {
        val fetched = runCatching { client.getText(UpdateManifestUrls.of(channel)) }
        val raw = fetched.getOrNull()
            ?: return@withContext UpdateCheckResult.Failed(fetched.exceptionOrNull().toCheckFailure())
        when (val decoded = UpdateManifestCodec.decode(raw)) {
            is UpdateManifestResult.Invalid -> UpdateCheckResult.Failed(UpdateCheckFailure.INVALID_MANIFEST)
            is UpdateManifestResult.Valid ->
                if (decoded.manifest.versionCode <= BuildConfig.VERSION_CODE) {
                    UpdateCheckResult.UpToDate
                } else {
                    UpdateCheckResult.Available(decoded.manifest)
                }
        }
    }

    override suspend fun downloadAndInstall(manifest: UpdateManifest): UpdateInstallState {
        cancelled.set(false)
        _installState.value = UpdateInstallState.Downloading(0, manifest.sizeBytes)
        val target = File(apkDir(), APK_NAME)
        return withContext(Dispatchers.IO) {
            runCatching {
                client.download(
                    url = manifest.apkUrl,
                    destination = target,
                    onProgress = { written ->
                        // StateFlow 允许从任意线程写；界面用 collectAsStateWithLifecycle 收。
                        _installState.value = UpdateInstallState.Downloading(written, manifest.sizeBytes)
                    },
                    isCancelled = { cancelled.get() },
                )
            }.fold(
                onSuccess = { deliver(target, manifest) },
                onFailure = { error ->
                    target.delete()
                    if (error is DownloadCancelledException) {
                        UpdateInstallState.Cancelled
                    } else {
                        UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.NETWORK)
                    }
                },
            ).also { _installState.value = it }
        }
    }

    override suspend fun installPending(): UpdateInstallState = withContext(Dispatchers.IO) {
        val apk = pendingApk
        if (apk == null || !apk.isFile) {
            // 上一次的包已经没了（被系统清理 / 用户取消）：回到「还没下载」，让用户重新点更新。
            return@withContext UpdateInstallState.Cancelled.also { _installState.value = it }
        }
        val result = handOver(apk)
        _installState.value = result
        result
    }

    override fun cancel() {
        cancelled.set(true)
    }

    override fun resetInstallState() {
        _installState.value = UpdateInstallState.Idle
    }

    override suspend fun clearCachedApk() = withContext(Dispatchers.IO) {
        pendingApk = null
        apkDir().listFiles()?.forEach { it.delete() }
        Unit
    }

    /** 校验 → 交付。校验失败必须删包：半截包留在缓存里只会被误装。 */
    private fun deliver(file: File, manifest: UpdateManifest): UpdateInstallState {
        _installState.value = UpdateInstallState.Verifying
        val info = runCatching {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull()
        val verification = UpdateApkVerifier.verify(
            file = file,
            manifest = manifest,
            actualPackageName = info?.packageName,
            actualVersionCode = info?.let { archive -> archive.longVersionCode.toInt() },
        )
        if (verification is ApkVerification.Failed) {
            file.delete()
            return UpdateInstallState.Failed(verification.reason.toInstallFailure())
        }
        pendingApk = file
        return handOver(file)
    }

    /** 交给系统安装器；没给「安装未知应用」权限时先引导，不在这里替用户开。 */
    private fun handOver(file: File): UpdateInstallState {
        if (!installer.canInstall()) return UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.NEED_INSTALL_PERMISSION)
        val launched = installer.install(file)
        return if (launched) UpdateInstallState.HandedToInstaller else UpdateInstallState.Failed(UpdateInstallState.Failed.Failure.LAUNCH_FAILED)
    }

    /** 安装包只放缓存目录：装成功后进程被系统杀掉，下次启动统一清理。 */
    private fun apkDir(): File = File(context.cacheDir, "updates")

    companion object {
        private const val APK_NAME = "zhanbu-update.apk"
    }
}

/**
 * 拉清单失败 → 给用户的结论（PRD FR-13.1）。
 *
 * 404 是「这个渠道还没有发布版本」：稳定版清单要等第一个正式版才存在，
 * 预览版用户切到稳定版时这是正常状态，不该说成网络故障。
 */
internal fun Throwable?.toCheckFailure(): UpdateCheckFailure =
    if (this is HttpStatusException && statusCode == 404) {
        UpdateCheckFailure.NO_RELEASE
    } else {
        UpdateCheckFailure.NETWORK
    }
