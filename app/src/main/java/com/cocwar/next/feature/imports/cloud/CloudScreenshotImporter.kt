package com.cocwar.next.feature.imports.cloud

import android.content.Context
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudCsvBuilder
import com.cocwar.next.domain.cloud.CloudError
import com.cocwar.next.domain.cloud.CloudErrorKind
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudPromptTask
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResponseParser
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.repository.RosterRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 云端截图通道（M4）：相册截图 → 云识别 → 战报 CSV。
 *
 * 与花名册通道的差异只有三处（提示词任务、解析器、CSV 生成器），
 * 其余流程全部在 [CloudRecognitionPipeline]；本类只做入口与差异装配。
 * 输出是**可直接交给现有 CSV 通道**的文本，后续预览/身份/保存链路完全复用。
 */
@Singleton
class CloudScreenshotImporter @Inject constructor(
    @ApplicationContext context: Context,
    rosterRepository: RosterRepository,
    ocrService: CloudOcrService,
) : CloudWarRecognizer {

    private val pipeline = CloudRecognitionPipeline(
        contentResolver = context.contentResolver,
        rosterRepository = rosterRepository,
        ocrService = ocrService,
    )

    /** 解码替换缝（测试注入内存 Bitmap）；转发到管线，生产行为不变。 */
    internal var imageSource: CloudImageSource
        get() = pipeline.imageSource
        set(value) { pipeline.imageSource = value }

    /** 压缩替换缝（测试断言尺寸/质量参数）；转发到管线。 */
    internal var imageCompressor: CloudImageCompressor
        get() = pipeline.imageCompressor
        set(value) { pipeline.imageCompressor = value }

    override suspend fun recognize(
        uris: List<Uri>,
        type: WarType,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome = pipeline.run(
        uris = uris,
        profile = profile,
        promptSettings = promptSettings,
        promptTemplate = promptSettings.warPrompt,
        task = CloudPromptTask.WAR_REPORT,
        parse = CloudResponseParser::parseWar,
        toCsv = { rows -> CloudCsvBuilder.warCsv(rows, type) },
        onPhase = onPhase,
    )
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
