package com.cocwar.next.feature.imports.cloud

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudCsvBuilder
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudParseResult
import com.cocwar.next.domain.cloud.CloudPromptRenderer
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudPromptTask
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResponseParser
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.RosterRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 云端截图通道的实现（M4）：相册截图 → 解码 → 自动裁剪 → JPEG 压缩 → 提示词 + 云识别 → CSV。
 *
 * 关键约束：
 * - **不接触 API Key**：调用 [CloudOcrService]，由 data 层从加密存储解析 Key；
 * - 裁剪只是「能省流量就省」的优化：竖屏/检测失败/收益不足一律回退整图，
 *   绝不为了裁剪把姓名/星数切掉（[CloudWarCropHeuristic]）；
 * - 输出是**可直接交给现有 CSV 通道**的文本，后续预览/身份/保存链路完全复用。
 */
@Singleton
class CloudScreenshotImporter @Inject constructor(
    @ApplicationContext context: Context,
    private val rosterRepository: RosterRepository,
    private val ocrService: CloudOcrService,
) : CloudWarRecognizer {

    /** 解码替换缝；生产用 Android ImageDecoder，测试注入内存 Bitmap。 */
    internal var imageSource: CloudImageSource = AndroidCloudImageSource(context.contentResolver)

    /** 压缩替换缝；生产用 JPEG，测试注入固定字节并断言尺寸/质量参数。 */
    internal var imageCompressor: CloudImageCompressor = AndroidCloudImageCompressor()

    override suspend fun recognize(
        uris: List<Uri>,
        type: WarType,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome {
        if (uris.isEmpty()) {
            return CloudImportOutcome.Failure(CloudImportError(CloudImportErrorKind.EMPTY_SELECTION))
        }
        if (uris.size > MAX_CLOUD_IMAGES) {
            return CloudImportOutcome.Failure(CloudImportError(CloudImportErrorKind.TOO_MANY_IMAGES))
        }

        onPhase(CloudImportPhase.DECODING)
        val images = ArrayList<CloudImage>(uris.size)
        var cropPhaseReported = false
        for (uri in uris) {
            val decoded = imageSource.load(uri)
                ?: return CloudImportOutcome.Failure(CloudImportError(CloudImportErrorKind.IMAGE_UNREADABLE))
            val prepared = if (promptSettings.autoCrop) {
                val rect = CloudWarCropHeuristic.detect(decoded)
                if (rect == null) {
                    decoded
                } else {
                    if (!cropPhaseReported) {
                        onPhase(CloudImportPhase.CROPPING)
                        cropPhaseReported = true
                    }
                    CloudWarCropHeuristic.crop(decoded, rect)
                }
            } else {
                decoded
            }
            val bytes = compress(prepared, profile)
            if (bytes.isEmpty()) {
                return CloudImportOutcome.Failure(CloudImportError(CloudImportErrorKind.UNSUPPORTED_IMAGE))
            }
            images += CloudImage(bytes = bytes)
        }

        val rosterNames = rosterNames()
        val prompt = CloudPromptRenderer.render(
            template = promptSettings.warPrompt,
            roster = rosterNames,
            imageCount = images.size,
            task = CloudPromptTask.WAR_REPORT,
            includeRoster = promptSettings.includeRoster,
            appendOutputContract = promptSettings.appendOutputContract,
        )

        onPhase(CloudImportPhase.UPLOADING)
        val response = when (val result = ocrService.recognize(profile, prompt, images)) {
            is CloudResult.Failure -> return CloudImportOutcome.Failure(result.error.toImportError())
            is CloudResult.Success -> result.value
        }

        return when (val parsed = CloudResponseParser.parseWar(response.text)) {
            is CloudParseResult.Failure -> CloudImportOutcome.Failure(
                CloudImportError(CloudImportErrorKind.PARSE_FAILED, parsed.message),
            )

            // 解析器契约保证 Success 时 rows 非空（空数组按 Failure 返回）。
            is CloudParseResult.Success -> CloudImportOutcome.Success(
                csv = CloudCsvBuilder.warCsv(parsed.value, type),
                elapsedMs = response.elapsedMs,
                imageCount = images.size,
            )
        }
    }

    private fun compress(bitmap: Bitmap, profile: CloudProviderProfile): ByteArray =
        imageCompressor.compress(bitmap, profile.imageMaxSide, profile.imageQuality)

    /** 在册名字按「职位等级 → sortOrder」取前 60 个注入提示词（与提示词通道口径一致）。 */
    private suspend fun rosterNames(): List<String> =
        rosterRepository.observeRoster()
            .first()
            .sortedWith(compareBy({ it.entry.role.order }, { it.entry.sortOrder }))
            .map { it.member.canonicalName }
            .take(ROSTER_INJECTION_LIMIT)

    private companion object {
        /** PRD FR-9.3：名单注入最多 60 个名字。 */
        const val ROSTER_INJECTION_LIMIT = 60
    }
}

/** 云服务错误 → 可展示的导入错误（不泄露 Key / 请求体）。 */
internal fun CloudError.toImportError(): CloudImportError = when (kind) {
    CloudErrorKind.NO_API_KEY -> CloudImportError(
        kind = CloudImportErrorKind.NO_API_KEY,
        detail = message.takeIf { it.isNotBlank() },
    )
    CloudErrorKind.NETWORK -> CloudImportError(CloudImportErrorKind.NETWORK)
    CloudErrorKind.AUTH -> CloudImportError(CloudImportErrorKind.AUTH)
    CloudErrorKind.HTTP -> CloudImportError(
        kind = CloudImportErrorKind.HTTP,
        detail = message.takeIf { it.isNotBlank() },
    )

    CloudErrorKind.INVALID_RESPONSE -> CloudImportError(CloudImportErrorKind.INVALID_RESPONSE)
    CloudErrorKind.UNSUPPORTED_PROTOCOL -> CloudImportError(CloudImportErrorKind.UNSUPPORTED_PROTOCOL)
    CloudErrorKind.UNSUPPORTED_IMAGE -> CloudImportError(CloudImportErrorKind.UNSUPPORTED_IMAGE)
}
