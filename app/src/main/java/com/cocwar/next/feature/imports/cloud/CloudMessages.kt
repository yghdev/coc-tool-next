package com.cocwar.next.feature.imports.cloud

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R

/**
 * 云端通道的失败类型 → 中文文案（唯一映射点；ViewModel 不拼文案）。
 *
 * 所有错误都保证**不包含 API Key / 请求体**：HTTP 错误只展示服务商返回的截断消息。
 */
@Composable
internal fun cloudImportErrorText(error: CloudImportError): String = when (error.kind) {
    CloudImportErrorKind.NO_PROFILE -> stringResource(R.string.imports_cloud_error_no_profile)
    CloudImportErrorKind.NO_API_KEY -> {
        val detail = error.detail?.takeIf { it.isNotBlank() }
        if (detail == null) {
            stringResource(R.string.imports_cloud_error_no_api_key)
        } else {
            stringResource(R.string.imports_cloud_error_no_api_key_detail, detail)
        }
    }
    CloudImportErrorKind.TOO_MANY_IMAGES -> stringResource(R.string.imports_cloud_error_too_many)
    CloudImportErrorKind.EMPTY_SELECTION -> stringResource(R.string.imports_cloud_error_empty_selection)
    CloudImportErrorKind.IMAGE_UNREADABLE -> stringResource(R.string.imports_cloud_error_image_unreadable)
    CloudImportErrorKind.NETWORK -> stringResource(R.string.imports_cloud_error_network)
    CloudImportErrorKind.AUTH -> stringResource(R.string.imports_cloud_error_auth)
    CloudImportErrorKind.HTTP -> {
        val detail = error.detail?.takeIf { it.isNotBlank() }
        if (detail == null) {
            stringResource(R.string.imports_cloud_error_http_generic)
        } else {
            stringResource(R.string.imports_cloud_error_http, detail)
        }
    }

    CloudImportErrorKind.INVALID_RESPONSE -> stringResource(R.string.imports_cloud_error_invalid_response)
    CloudImportErrorKind.UNSUPPORTED_PROTOCOL ->
        stringResource(R.string.imports_cloud_error_unsupported_protocol)

    CloudImportErrorKind.UNSUPPORTED_IMAGE -> stringResource(R.string.imports_cloud_error_unsupported_image)
    CloudImportErrorKind.PARSE_FAILED -> {
        val detail = error.detail?.takeIf { it.isNotBlank() }
        if (detail == null) {
            stringResource(R.string.imports_cloud_error_parse_generic)
        } else {
            stringResource(R.string.imports_cloud_error_parse, detail)
        }
    }

    CloudImportErrorKind.UNKNOWN -> stringResource(R.string.imports_cloud_error_unknown)
}

/** 进度覆盖层文案：必须说明当前在做什么（UI-DESIGN-SPEC 加载状态要求）。 */
@Composable
internal fun cloudImportProgressText(state: CloudImportUiState): String = when (state) {
    is CloudImportUiState.Preparing -> when (state.phase) {
        CloudImportPhase.DECODING -> stringResource(R.string.imports_cloud_progress_decoding)
        CloudImportPhase.CROPPING -> stringResource(R.string.imports_cloud_progress_cropping)
        CloudImportPhase.UPLOADING -> stringResource(R.string.imports_cloud_progress_uploading)
    }

    CloudImportUiState.Uploading -> stringResource(R.string.imports_cloud_progress_uploading)
    else -> stringResource(R.string.imports_cloud_progress_decoding)
}
