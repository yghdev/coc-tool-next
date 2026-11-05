package com.cocwar.next.feature.imports.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.rosterMember

/**
 * importer 测试公共夹具：在册名单、合成截图、可注入的 harness。
 *
 * 单独成文件的原因：裁剪/压缩/提示词与失败分类分两个测试类，
 * 共享构造逻辑不值得各写一遍（也避免单文件超过 400 行）。
 */
internal fun cloudTestRoster(): FakeRosterRepository = FakeRosterRepository(
    roster = listOf(
        rosterMember(1, "余味", Role.LEADER),
        rosterMember(2, "阿强", Role.ELDER),
    ),
)

/** 合成一张横屏 COC 截图：深色背景 + 中间浅色表格（800x400，表格 200..600 x 100..300）。 */
internal fun cloudTableBitmap(
    width: Int = 800,
    height: Int = 400,
    left: Int = 200,
    right: Int = 600,
    top: Int = 100,
    bottom: Int = 300,
): Bitmap {
    val background = Color.rgb(20, 30, 45)
    val table = Color.rgb(235, 225, 195)
    val pixels = IntArray(width * height) { background }
    for (y in top until bottom) {
        for (x in left until right) {
            pixels[y * width + x] = table
        }
    }
    return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
}

/** 竖屏合成截图（用于验证「竖屏回退整图」）。 */
internal fun cloudPortraitBitmap(): Bitmap = cloudTableBitmap(
    width = 400,
    height = 800,
    left = 100,
    right = 300,
    top = 200,
    bottom = 600,
)

/** 已装好假图片源/假压缩器的 harness，并提供阶段记录与便捷识别调用。 */
internal class CloudImporterHarness(
    val importer: CloudScreenshotImporter,
    val compressor: RecordingCloudImageCompressor,
    val uris: List<Uri>,
) {

    val phases: MutableList<CloudImportPhase> = mutableListOf()

    fun recordPhase(phase: CloudImportPhase) {
        phases += phase
    }

    suspend fun recognize(
        type: WarType = WarType.WAR,
        promptSettings: CloudPromptSettings = CloudPromptSettings(),
        profile: CloudProviderProfile = testCloudProfile(),
    ): CloudImportOutcome = importer.recognize(
        uris = uris,
        type = type,
        profile = profile,
        promptSettings = promptSettings,
        onPhase = ::recordPhase,
    )
}

/** 构造 harness：每个 Bitmap 对应一个虚构的 content:// Uri。 */
internal fun cloudHarness(
    context: Context,
    rosterRepository: FakeRosterRepository,
    ocrService: FakeCloudOcrService,
    vararg bitmaps: Bitmap,
): CloudImporterHarness {
    val uris = bitmaps.indices.map { Uri.parse("content://test/image-$it") }
    val bitmapsByUri = uris.mapIndexed { index, uri -> uri.toString() to bitmaps[index] }.toMap()
    val compressor = RecordingCloudImageCompressor()
    val importer = CloudScreenshotImporter(context, rosterRepository, ocrService)
    importer.imageSource = FakeCloudImageSource(bitmapsByUri)
    importer.imageCompressor = compressor
    return CloudImporterHarness(importer = importer, compressor = compressor, uris = uris)
}
