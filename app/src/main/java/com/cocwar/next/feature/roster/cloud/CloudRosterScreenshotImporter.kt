package com.cocwar.next.feature.roster.cloud

import android.content.Context
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudCsvBuilder
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudParseResult
import com.cocwar.next.domain.cloud.CloudPromptRenderer
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudPromptTask
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResponseParser
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.feature.imports.cloud.AndroidCloudImageCompressor
import com.cocwar.next.feature.imports.cloud.AndroidCloudImageSource
import com.cocwar.next.feature.imports.cloud.CloudImageCompressor
import com.cocwar.next.feature.imports.cloud.CloudImageSource
import com.cocwar.next.feature.imports.cloud.CloudImportError
import com.cocwar.next.feature.imports.cloud.CloudImportErrorKind
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.CloudWarCropHeuristic
import com.cocwar.next.feature.imports.cloud.MAX_CLOUD_IMAGES
import com.cocwar.next.feature.imports.cloud.toImportError
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * 花名册截图云识别实现（M4 收尾）：截图 → 解码 → 自动裁剪 → 压缩 → 提示词 → 云识别 → roster CSV。
 *
 * 复用而非复制：
 * - 图片解码/压缩直接用 `feature/imports/cloud` 的 [AndroidCloudImageSource] /
 *   [AndroidCloudImageCompressor] 与 [CloudImageSource] / [CloudImageCompressor] 契约；
 * - 裁剪直接用 [CloudWarCropHeuristic]（花名册截图同样是「深色背景 + 浅色表格」，
 *   竖屏/检测失败自动回退整图）；
 * - 错误映射直接用 `CloudError.toImportError()`，结果类型复用 [CloudImportOutcome]。
 *
 * 输出 `名字,职位` CSV，可直接交给现有 [com.cocwar.next.domain.roster.RosterBatchParser]
 * 进入四类差异预览；本类不写库、不碰 Key（Key 在 data 层 `CloudOcrService` 内解析）。
 */
@Singleton
class CloudRosterScreenshotImporter @Inject constructor(
    @ApplicationContext context: Context,
    private val rosterRepository: RosterRepository,
    private val ocrService: CloudOcrService,
) : CloudRosterRecognizer {

    /** 解码替换缝；生产用 Android ImageDecoder，测试注入内存 Bitmap。 */
    internal var imageSource: CloudImageSource = AndroidCloudImageSource(context.contentResolver)

    /** 压缩替换缝；测试注入固定字节并断言尺寸/质量参数。 */
    internal var imageCompressor: CloudImageCompressor = AndroidCloudImageCompressor()

    override suspend fun recognize(
        uris: List<Uri>,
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
            val bytes = imageCompressor.compress(prepared, profile.imageMaxSide, profile.imageQuality)
            if (bytes.isEmpty()) {
                return CloudImportOutcome.Failure(CloudImportError(CloudImportErrorKind.UNSUPPORTED_IMAGE))
            }
            images += CloudImage(bytes = bytes)
        }

        val prompt = CloudPromptRenderer.render(
            template = promptSettings.rosterPrompt,
            roster = rosterNames(),
            imageCount = images.size,
            task = CloudPromptTask.ROSTER,
            includeRoster = promptSettings.includeRoster,
            appendOutputContract = promptSettings.appendOutputContract,
        )

        onPhase(CloudImportPhase.UPLOADING)
        val response = when (val result = ocrService.recognize(profile, prompt, images)) {
            is CloudResult.Failure -> return CloudImportOutcome.Failure(result.error.toImportError())
            is CloudResult.Success -> result.value
        }

        return when (val parsed = CloudResponseParser.parseRoster(response.text)) {
            is CloudParseResult.Failure -> CloudImportOutcome.Failure(
                CloudImportError(CloudImportErrorKind.PARSE_FAILED, parsed.message),
            )

            // roster CSV（表头 + 名字,职位）可直接喂 RosterBatchParser；空名单由下游「新名单为空」拦截。
            is CloudParseResult.Success -> CloudImportOutcome.Success(
                CloudCsvBuilder.rosterCsv(parsed.value),
            )
        }
    }

    /** 在册名字按「职位等级 → sortOrder」取前 60 个注入提示词（与战报/花名册提示词口径一致）。 */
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
