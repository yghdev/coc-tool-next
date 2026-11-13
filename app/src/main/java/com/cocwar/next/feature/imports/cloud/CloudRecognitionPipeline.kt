package com.cocwar.next.feature.imports.cloud

import android.content.ContentResolver
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudImage
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudParseResult
import com.cocwar.next.domain.cloud.CloudPromptRenderer
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudPromptTask
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResult
import com.cocwar.next.domain.repository.RosterRepository
import kotlinx.coroutines.flow.first

/**
 * 云识别管线（M4）：截图 → 解码 → 可选裁剪 → 压缩 → 提示词 → 云识别 → 解析 → CSV。
 *
 * 战报与花名册两个通道**只**在三处不同：提示词模板/任务、响应解析器、CSV 生成器。
 * 其余环节（张数校验、解码失败、裁剪回退、压缩失败、名单注入、错误映射）必须完全一致——
 * 否则一条通道修好的隐私或容错问题会在另一条里原样复现。所以收敛到这一处，
 * 两个 importer 只负责把差异作为参数传进来。
 *
 * 隐私约束不变：本类不接触 API Key（[CloudOcrService] 在 data 层解析），
 * 也不写任何本地状态；成功只产出 CSV 文本。
 */
internal class CloudRecognitionPipeline(
    contentResolver: ContentResolver,
    private val rosterRepository: RosterRepository,
    private val ocrService: CloudOcrService,
) {

    /** 解码替换缝；生产用 Android ImageDecoder，测试注入内存 Bitmap。 */
    internal var imageSource: CloudImageSource = AndroidCloudImageSource(contentResolver)

    /** 压缩替换缝；生产用 JPEG，测试注入固定字节并断言尺寸/质量参数。 */
    internal var imageCompressor: CloudImageCompressor = AndroidCloudImageCompressor()

    /**
     * @param promptTemplate 该通道的用户可编辑提示词（warPrompt / rosterPrompt）
     * @param task 提示词任务类型，决定占位符与输出契约
     * @param parse 把模型原始文本解析成结构化行
     * @param toCsv 把结构化行转成下游可直接消费的 CSV
     * @param onPhase 阶段回调（解码/裁剪/上传），由 ViewModel 转成进度状态
     */
    suspend fun <T> run(
        uris: List<Uri>,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        promptTemplate: String,
        task: CloudPromptTask,
        parse: (String) -> CloudParseResult<T>,
        toCsv: (T) -> String,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome {
        if (uris.isEmpty()) {
            return failure(CloudImportErrorKind.EMPTY_SELECTION)
        }
        if (uris.size > MAX_CLOUD_IMAGES) {
            return failure(CloudImportErrorKind.TOO_MANY_IMAGES)
        }

        onPhase(CloudImportPhase.DECODING)
        val images = ArrayList<CloudImage>(uris.size)
        var cropPhaseReported = false
        for (uri in uris) {
            val decoded = imageSource.load(uri)
                ?: return failure(CloudImportErrorKind.IMAGE_UNREADABLE)
            val prepared = if (promptSettings.autoCrop) {
                val rect = CloudWarCropHeuristic.detect(decoded)
                if (rect == null) {
                    // 竖屏/检测失败/收益不足一律回退整图：绝不为了省流量把姓名或星数切掉。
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
                return failure(CloudImportErrorKind.UNSUPPORTED_IMAGE)
            }
            images += CloudImage(bytes = bytes)
        }

        val prompt = CloudPromptRenderer.render(
            template = promptTemplate,
            roster = rosterNames(),
            imageCount = images.size,
            task = task,
            includeRoster = promptSettings.includeRoster,
            appendOutputContract = promptSettings.appendOutputContract,
        )

        onPhase(CloudImportPhase.UPLOADING)
        val response = when (val result = ocrService.recognize(profile, prompt, images)) {
            is CloudResult.Failure -> return CloudImportOutcome.Failure(result.error.toImportError())
            is CloudResult.Success -> result.value
        }

        return when (val parsed = parse(response.text)) {
            is CloudParseResult.Failure -> CloudImportOutcome.Failure(
                CloudImportError(CloudImportErrorKind.PARSE_FAILED, parsed.message),
            )

            is CloudParseResult.Success -> CloudImportOutcome.Success(
                csv = toCsv(parsed.value),
                elapsedMs = response.elapsedMs,
                imageCount = images.size,
            )
        }
    }

    private fun failure(kind: CloudImportErrorKind): CloudImportOutcome.Failure =
        CloudImportOutcome.Failure(CloudImportError(kind))

    /** 在册名字按「职位等级 → sortOrder」取前 60 个注入提示词（PRD FR-9.3）。 */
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
