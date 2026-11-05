package com.cocwar.next.feature.roster.cloud

import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportPhase

/** 花名册截图选中后、上传前的隐私确认材料（不含任何 Key）。 */
data class CloudRosterSelection(
    val uris: List<Uri>,
    val profile: CloudProviderProfile,
    val promptSettings: CloudPromptSettings,
    /** 本次提示词会附带多少个在册名字（includeRoster=false 时为 0）。 */
    val rosterNameCount: Int,
)

/**
 * 花名册云识别状态机（M4 收尾）。
 *
 * 与战报云通道同构，但**没有 WarType**：花名册只有一份名单。
 * 错误类型复用 `feature/imports/cloud` 的 [CloudImportError]，界面文案也复用同一套映射，
 * 避免两条云通道各写一套错误码。
 */
sealed interface CloudRosterImportUiState {

    data object Idle : CloudRosterImportUiState

    /** 准备阶段：解码 / 自动裁剪。 */
    data class Preparing(val phase: CloudImportPhase) : CloudRosterImportUiState

    /** 已选好截图，等待用户确认「截图将上传到该服务商」。 */
    data class Confirming(val selection: CloudRosterSelection) : CloudRosterImportUiState

    /** 上传并等待识别结果。 */
    data object Uploading : CloudRosterImportUiState

    /** 失败；[CloudImportError.needsSettings] 决定是引导设置还是普通提示。 */
    data class Error(val error: CloudImportError) : CloudRosterImportUiState

    /** 正在准备或上传：按钮禁用、阻止重复触发。 */
    val isBusy: Boolean
        get() = this is Preparing || this is Uploading

    /** 正在等待用户确认隐私弹层。 */
    val isConfirming: Boolean
        get() = this is Confirming
}
