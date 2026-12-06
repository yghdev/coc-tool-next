package com.cocwar.next.feature.update

import com.cocwar.next.domain.repository.UpdateCheckFailure
import com.cocwar.next.domain.repository.UpdateInstallState
import com.cocwar.next.domain.update.UpdateChannel
import com.cocwar.next.domain.update.UpdateManifest

/** 版本行的五种状态：界面只按它画，不再自己推断。 */
enum class UpdateRowStatus {
    /** 还没检查过。 */
    IDLE,

    CHECKING,

    LATEST,

    /** 发现新版本（用户可能点过「跳过此版本」，见 [UpdateUiState.skipped]）。 */
    AVAILABLE,

    /** 检查失败（网络 / 清单非法）。 */
    FAILED,

    /** 这个渠道还没有发布版本（例如正式版尚未发布时的稳定版渠道）。 */
    NO_RELEASE,
}

/**
 * 设置页「版本」行与更新弹窗的全部状态（PRD FR-13.4）。
 *
 * 单一状态源：版本行、弹窗、下载进度都从它派生，避免「行显示有新版本、弹窗却没了」这类错位。
 *
 * @param installedVersionName 本机版本（只展示，不参与比较）
 * @param manifest 有新版本时的清单；其余状态为 null
 * @param skipped 用户对该版本点过「跳过此版本」
 * @param lastCheckedAt 上次检查的时刻（epoch ms），null = 从没检查过
 * @param failure 检查失败原因（界面据此选文案）
 * @param promptVisible 更新弹窗是否可见（用户点「稍后」后变 false，版本行仍在）
 * @param installState 下载 / 校验 / 交付状态
 * @param channel 当前生效的更新渠道（FR-13.6）
 * @param channelIsDefault true = 用户没选过，渠道跟随安装包
 */
data class UpdateUiState(
    val installedVersionName: String,
    val rowStatus: UpdateRowStatus = UpdateRowStatus.IDLE,
    val manifest: UpdateManifest? = null,
    val skipped: Boolean = false,
    val lastCheckedAt: Long? = null,
    val failure: UpdateCheckFailure? = null,
    val promptVisible: Boolean = false,
    val installState: UpdateInstallState = UpdateInstallState.Idle,
    val channel: UpdateChannel = UpdateChannel.STABLE,
    val channelIsDefault: Boolean = true,
) {
    /** 新版本号（展示用）；没有新版本时为 null。 */
    val availableVersionName: String?
        get() = manifest?.versionName

    /**
     * 现在能不能切渠道：下载 / 校验 / 已交给安装器时不行（半截包会和新清单混在一起）；
     * 失败与已取消可以——用户往往正是想换条渠道再试。
     */
    val canSwitchChannel: Boolean
        get() = when (installState) {
            is UpdateInstallState.Downloading,
            is UpdateInstallState.Verifying,
            is UpdateInstallState.HandedToInstaller,
            -> false
            else -> true
        }
}
