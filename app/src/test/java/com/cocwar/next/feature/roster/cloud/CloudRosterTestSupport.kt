package com.cocwar.next.feature.roster.cloud

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.model.Role
import com.cocwar.next.feature.imports.FakeRosterRepository
import com.cocwar.next.feature.imports.rosterMember
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import com.cocwar.next.feature.imports.cloud.FakeCloudImageSource
import com.cocwar.next.feature.imports.cloud.FakeCloudOcrService
import com.cocwar.next.feature.imports.cloud.RecordingCloudImageCompressor
import com.cocwar.next.feature.imports.cloud.testCloudProfile
import kotlinx.coroutines.CompletableDeferred

/** 一份包含三种职位的合法花名册 JSON（供 importer 解析测试）。 */
internal const val VALID_ROSTER_JSON: String = """{"members":[
  {"name":"余味","role":"首领"},
  {"name":"阿强","role":"长老"},
  {"name":"小北","role":"成员"}
]}"""

/** 假识别器直接返回的 roster CSV（截图「名字,职位」，可直接喂 RosterBatchParser）。 */
internal const val ROSTER_TEST_CSV: String = """名字,职位
余味,首领
阿强,长老
小北,成员
"""

/** 测试用花名册（在册 2 人，职位不同，用于验证名字注入与职位解析）。 */
internal fun cloudRosterTestRoster(): FakeRosterRepository = FakeRosterRepository(
    roster = listOf(
        rosterMember(1, "余味", Role.LEADER),
        rosterMember(2, "阿强", Role.ELDER),
    ),
)

/** 已装好假图片源/假压缩器的花名册 importer harness。 */
internal class CloudRosterHarness(
    val importer: CloudRosterScreenshotImporter,
    val compressor: RecordingCloudImageCompressor,
    val uris: List<Uri>,
) {

    val phases: MutableList<CloudImportPhase> = mutableListOf()

    fun recordPhase(phase: CloudImportPhase) {
        phases += phase
    }

    suspend fun recognize(
        promptSettings: CloudPromptSettings = CloudPromptSettings(),
        profile: CloudProviderProfile = testCloudProfile(),
    ): CloudImportOutcome = importer.recognize(
        uris = uris,
        profile = profile,
        promptSettings = promptSettings,
        onPhase = ::recordPhase,
    )
}

/** 构造 harness：每个 Bitmap 对应一个虚构的 content:// Uri。 */
internal fun cloudRosterHarness(
    context: Context,
    rosterRepository: FakeRosterRepository,
    ocrService: FakeCloudOcrService,
    vararg bitmaps: Bitmap,
): CloudRosterHarness {
    val uris = bitmaps.indices.map { Uri.parse("content://test/roster-$it") }
    val bitmapsByUri = uris.mapIndexed { index, uri -> uri.toString() to bitmaps[index] }.toMap()
    val compressor = RecordingCloudImageCompressor()
    val importer = CloudRosterScreenshotImporter(context, rosterRepository, ocrService)
    importer.imageSource = FakeCloudImageSource(bitmapsByUri)
    importer.imageCompressor = compressor
    return CloudRosterHarness(importer = importer, compressor = compressor, uris = uris)
}

/** 假花名册识别器：记录调用与参数，可用 [gate] 挂起以验证重复点击防抖。 */
internal class FakeCloudRosterRecognizer(
    var outcome: CloudImportOutcome = CloudImportOutcome.Success(ROSTER_TEST_CSV),
) : CloudRosterRecognizer {

    var calls: Int = 0
        private set
    var lastUris: List<Uri> = emptyList()
        private set
    var lastProfile: CloudProviderProfile? = null
        private set
    var lastSettings: CloudPromptSettings? = null
        private set
    val phases: MutableList<CloudImportPhase> = mutableListOf()

    var gate: CompletableDeferred<Unit>? = null

    override suspend fun recognize(
        uris: List<Uri>,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome {
        calls++
        lastUris = uris
        lastProfile = profile
        lastSettings = promptSettings
        onPhase(CloudImportPhase.DECODING)
        phases += CloudImportPhase.DECODING
        gate?.await()
        onPhase(CloudImportPhase.UPLOADING)
        phases += CloudImportPhase.UPLOADING
        return outcome
    }
}
