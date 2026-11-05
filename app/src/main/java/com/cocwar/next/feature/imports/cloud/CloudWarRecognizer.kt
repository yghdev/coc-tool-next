package com.cocwar.next.feature.imports.cloud

import android.net.Uri
import com.cocwar.next.domain.cloud.CloudPromptSettings
import com.cocwar.next.domain.cloud.CloudProviderProfile
import com.cocwar.next.domain.model.WarType
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 云端截图→CSV 的识别入口（feature 内部契约）。
 *
 * 抽成接口的目的：`CloudImportViewModel` 的单测可以注入「永不调用 / 可挂起」的假实现，
 * 精确验证「无配置/无 Key 不调用」「重复点击防抖」等行为；
 * 生产实现是 [CloudScreenshotImporter]（解码 → 裁剪 → 压缩 → 提示词 → 云识别 → CSV）。
 */
interface CloudWarRecognizer {

    /**
     * @param onPhase 阶段回调（解码/裁剪/上传），由 ViewModel 转成进度状态。
     */
    suspend fun recognize(
        uris: List<Uri>,
        type: WarType,
        profile: CloudProviderProfile,
        promptSettings: CloudPromptSettings,
        onPhase: (CloudImportPhase) -> Unit,
    ): CloudImportOutcome
}

/** Hilt 绑定：ViewModel 只依赖 [CloudWarRecognizer]，不关心 Android 解码细节。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CloudImportModule {

    @Binds
    @Singleton
    abstract fun bindCloudWarRecognizer(implementation: CloudScreenshotImporter): CloudWarRecognizer
}
