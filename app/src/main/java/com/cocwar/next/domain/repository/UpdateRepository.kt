package com.cocwar.next.domain.repository

import com.cocwar.next.domain.update.ApkVerifyFailure
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateManifest
import kotlinx.coroutines.flow.Flow

/** 检查更新失败的原因（界面文案由 UI 层映射，领域层不拼中文）。 */
enum class UpdateCheckFailure {
    /** 网络不通 / 超时 / 非 2xx。 */
    NETWORK,

    /** 回来了，但清单本身不合法（缺字段、http 链接、sha256 格式不对）。 */
    INVALID_MANIFEST,

    /**
     * 清单不存在（HTTP 404）。
     *
     * 现在只有预览版发行版，稳定版清单 `update.json` 要等首个正式版才发布；
     * 这不是网络故障，界面要说「这个渠道还没有版本」，而不是让用户去查网络。
     */
    NO_RELEASE,
}

/** 一次「检查更新」的结论。 */
sealed interface UpdateCheckResult {
    data class Available(val manifest: UpdateManifest) : UpdateCheckResult

    data object UpToDate : UpdateCheckResult

    data class Failed(val reason: UpdateCheckFailure) : UpdateCheckResult
}

/** 下载 → 校验 → 拉起安装器的过程状态（PRD FR-13.2 / 13.3）。 */
sealed interface UpdateInstallState {
    data object Idle : UpdateInstallState

    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateInstallState {
        /** 0..1；总长为 0（清单没给大小）时按 0 处理，界面走不确定进度。 */
        val fraction: Float
            get() = if (totalBytes <= 0L) 0f else (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    }

    /** 已落盘，正在算摘要并核对包名/版本号。 */
    data object Verifying : UpdateInstallState

    /** 已交给系统安装器——后面的「安装 / 取消」都在系统界面，App 不再介入。 */
    data object HandedToInstaller : UpdateInstallState

    data object Cancelled : UpdateInstallState

    data class Failed(val reason: Failure) : UpdateInstallState {
        /** 失败原因：下载阶段与校验阶段的失败都在这里，界面按文案 key 映射。 */
        enum class Failure {
            NETWORK,

            /** 用户允许「安装未知应用」之前先引导；引导回来可以再点一次安装。 */
            NEED_INSTALL_PERMISSION,
            SIZE,
            SHA256,
            PACKAGE,
            VERSION_CODE,

            /** 系统安装器拉不起来（极少数 ROM）。 */
            LAUNCH_FAILED,
        }
    }
}

/**
 * 应用内更新（PRD FR-13）。
 *
 * 领域层只声明「能做什么」，网络与系统交互全部在 `core/platform/update`。
 * 三个动作各自独立：检查不下载，下载不检查，取消只影响当前这一次下载。
 */
interface UpdateRepository {

    /** 当前下载/校验/交付状态；页面订阅它画进度。 */
    val installState: Flow<UpdateInstallState>

    /**
     * 按渠道拉取并解析更新清单；网络失败与清单非法分开报，便于界面说清原因。
     *
     * 渠道由调用方决定（偏好 → 默认跟随安装包），仓库不自己读偏好：
     * 这样同一份实现可以同时服务「自动检查」和「用户刚切换渠道后立刻重查」。
     */
    suspend fun check(channel: UpdateChannel): UpdateCheckResult

    /**
     * 下载 + 四道校验 + 拉起系统安装器。
     *
     * 返回最终状态（与 [installState] 最后一次发射一致），调用方据此决定提示文案。
     */
    suspend fun downloadAndInstall(manifest: UpdateManifest): UpdateInstallState

    /**
     * 用户在「安装未知应用」授权页回来后再点安装：复用已校验过的包，不重新下载。
     *
     * 没有可复用的包时返回 [UpdateInstallState.Cancelled]，界面据此回到「还没下载」。
     */
    suspend fun installPending(): UpdateInstallState

    /** 取消进行中的下载（已落盘的部分删除）。 */
    fun cancel()

    /**
     * 把「已交给系统安装器」复位成 Idle。
     *
     * 系统安装器没有回调：用户取消安装回到 App 时，若不复位，版本行会一直停留在
     * 「已交给安装器」，既不能重新下载也不能切渠道。
     */
    fun resetInstallState()

    /** 清理缓存里遗留的安装包：安装成功时进程会被系统杀掉，下次启动才删得掉。 */
    suspend fun clearCachedApk()
}

/** 校验失败原因 → 安装状态失败原因的唯一映射（避免两处各写一遍 when）。 */
fun ApkVerifyFailure.toInstallFailure(): UpdateInstallState.Failed.Failure = when (this) {
    ApkVerifyFailure.SIZE -> UpdateInstallState.Failed.Failure.SIZE
    ApkVerifyFailure.SHA256 -> UpdateInstallState.Failed.Failure.SHA256
    ApkVerifyFailure.PACKAGE -> UpdateInstallState.Failed.Failure.PACKAGE
    ApkVerifyFailure.VERSION_CODE -> UpdateInstallState.Failed.Failure.VERSION_CODE
}
