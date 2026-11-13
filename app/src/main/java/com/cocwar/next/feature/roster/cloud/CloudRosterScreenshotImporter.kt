package com.cocwar.next.feature.roster.cloud

import android.content.Context
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudCsvBuilder
import com.cocwar.next.domain.cloud.CloudOcrService
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudPromptTask
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.cloud.CloudResponseParser
import com.cocwar.next.domain.repository.RosterRepository
import com.cocwar.next.feature.imports.cloud.CloudImageCompressor
import com.cocwar.next.feature.imports.cloud.CloudImageSource
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.CloudRecognitionPipeline
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 花名册截图云识别（M4 收尾）：截图 → 云识别 → roster CSV。
 *
 * 与战报通道共用 [CloudRecognitionPipeline]（解码/裁剪/压缩/提示词/错误映射），
 * 差异只有三处：ROSTER 任务、花名册解析器、`名字,职位` CSV 生成器。
 * 输出可直接交给 [com.cocwar.next.domain.roster.RosterBatchParser] 进入四类差异预览；
 * 本类不写库、不碰 Key（Key 在 data 层 `CloudOcrService` 内解析）。
 */
@Singleton
class CloudRosterScreenshotImporter @Inject constructor(
    @ApplicationContext context: Context,
    rosterRepository: RosterRepository,
    ocrService: CloudOcrService,
) : CloudRosterRecognizer {

    private val pipeline = CloudRecognitionPipeline(
        contentResolver = context.contentResolver,
        rosterRepository = rosterRepository,
        ocrService = ocrService,
    )

    /** 解码替换缝（测试注入内存 Bitmap）；转发到管线，行为与战报通道一致。 */
    internal var imageSource: CloudImageSource
        get() = pipeline.imageSource
        set(value) { pipeline.imageSource = value }

    /** 压缩替换缝（测试断言尺寸/质量参数）；转发到管线。 */
    internal var imageCompressor: CloudImageCompressor
        get() = pipeline.imageCompressor
        set(value) { pipeline.imageCompressor = value }

    override suspend fun recognize(
        uris: List<Uri>,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome = pipeline.run(
        uris = uris,
        profile = profile,
        promptSettings = promptSettings,
        promptTemplate = promptSettings.rosterPrompt,
        task = CloudPromptTask.ROSTER,
        parse = CloudResponseParser::parseRoster,
        toCsv = CloudCsvBuilder::rosterCsv,
        onPhase = onPhase,
    )
}
