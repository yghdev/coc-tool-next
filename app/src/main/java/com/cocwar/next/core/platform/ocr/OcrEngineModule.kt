package com.cocwar.next.core.platform.ocr

import cococr.OcrTransport
import cococr.android.AndroidTransport
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** OCR 平台能力绑定：接口给 App 层用，实现来自 ocr-kit android 适配。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class OcrEngineModule {

    @Binds
    @Singleton
    abstract fun bindOcrKeyVault(implementation: AndroidKeystoreKeyVault): OcrKeyVault
}

/** HTTP transport 来自 ocr-kit android 适配（无 Hilt 注解，这里 @Provides 装配）。 */
@Module
@InstallIn(SingletonComponent::class)
object OcrTransportModule {

    @Provides
    @Singleton
    fun provideOcrTransport(): OcrTransport = AndroidTransport()
}
