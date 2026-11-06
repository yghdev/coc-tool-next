package com.cocwar.next.feature.imports.cloud

import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.model.WarType

/** 一次最多识别的截图数（相册多选上限）。 */
const val MAX_CLOUD_IMAGES: Int = 9

/** 云端截图识别当前所处的阶段（用于进度覆盖层文案）。 */
enum class CloudImportPhase {
    /** 读取/解码相册图片。 */
    DECODING,

    /** 表格区域自动裁剪。 */
    CROPPING,

    /** 上传图片并等待模型返回。 */
    UPLOADING,
}

/** 云端通道的失败分类；界面按类型映射中文文案，`needsSettings` 时引导去设置。 */
enum class CloudImportErrorKind {
    NO_PROFILE,
    NO_API_KEY,
    TOO_MANY_IMAGES,
    EMPTY_SELECTION,
    IMAGE_UNREADABLE,
    NETWORK,
    AUTH,
    HTTP,
    INVALID_RESPONSE,
    UNSUPPORTED_PROTOCOL,
    UNSUPPORTED_IMAGE,
    PARSE_FAILED,
    UNKNOWN,
}

/** 可展示的云端识别错误。 */
data class CloudImportError(
    val kind: CloudImportErrorKind,
    /** 数据层/解析器补充诊断；可能为空，界面按 kind 兜底文案。 */
    val detail: String? = null,
) {
    /** 是否需要引导用户去「云端 OCR 设置」：没有配置或没有 Key。 */
    val needsSettings: Boolean
        get() = kind == CloudImportErrorKind.NO_PROFILE || kind == CloudImportErrorKind.NO_API_KEY
}

/** 用户在相册里选好截图后、上传前的待确认信息（隐私弹层展示，不含任何 Key）。 */
data class CloudPendingSelection(
    val uris: List<Uri>,
    val type: WarType,
    val profile: CloudProviderProfile,
    val promptSettings: CloudPromptSettings,
    /** 本次提示词会附带多少个在册名字（includeRoster=false 时为 0）。 */
    val rosterNameCount: Int,
)

/** 云端截图通道状态机。 */
sealed interface CloudImportUiState {

    data object Idle : CloudImportUiState

    /** 准备阶段：解码 / 自动裁剪。 */
    data class Preparing(val phase: CloudImportPhase) : CloudImportUiState

    /** 已选好截图，等待用户确认「截图将上传到该服务商」。 */
    data class Confirming(val selection: CloudPendingSelection) : CloudImportUiState

    /** 上传并等待识别结果。 */
    data object Uploading : CloudImportUiState

    /** 失败；[CloudImportError.needsSettings] 决定是引导设置还是普通提示。 */
    data class Error(val error: CloudImportError) : CloudImportUiState

    /** 正在准备或上传：按钮禁用、阻止重复触发。 */
    val isBusy: Boolean
        get() = this is Preparing || this is Uploading
}

/** 识别结果：成功给出可直接交给现有 CSV 通道的文本。 */
sealed interface CloudImportOutcome {

    /**
     * @param elapsedMs 服务端往返耗时（来自 OCR 客户端计时），用于向用户展示与排查慢请求
     * @param imageCount 本次上传的图片张数
     */
    data class Success(
        val csv: String,
        val elapsedMs: Long = 0L,
        val imageCount: Int = 0,
    ) : CloudImportOutcome

    data class Failure(val error: CloudImportError) : CloudImportOutcome
}
