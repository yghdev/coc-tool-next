package com.cocwar.next.feature.roster.cloud

import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.feature.imports.cloud.CloudImportOutcome
import com.cocwar.next.feature.imports.cloud.CloudImportPhase
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 花名册截图 → roster CSV 的识别入口（M4 收尾）。
 *
 * 抽成接口的目的与战报通道一致：ViewModel 单测可注入「不调用 / 可挂起」的假实现，
 * 生产实现是 [CloudRosterScreenshotImporter]（解复用 imports.cloud 的图片管线与裁剪）。
 */
interface CloudRosterRecognizer {

    /**
     * @param onPhase 阶段回调（解码/裁剪/上传），由 ViewModel 转成进度状态。
     */
    suspend fun recognize(
        uris: List<Uri>,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome
}

/** Hilt 绑定：ViewModel 只依赖 [CloudRosterRecognizer]。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CloudRosterImportModule {

    @Binds
    @Singleton
    abstract fun bindCloudRosterRecognizer(
        implementation: CloudRosterScreenshotImporter,
    ): CloudRosterRecognizer
}
