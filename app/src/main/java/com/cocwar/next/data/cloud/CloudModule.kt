package com.cocwar.next.data.cloud

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * 云通道的 Hilt 装配（M4）。
 *
 * 这里只提供「具体实现不可被 UI 替换」的底层依赖（HTTP 传输 / 加密器 / Key 存储）；
 * 上层接口 `CloudOcrClient`、`CloudOcrService`、`CloudConfigRepository` 的绑定在
 * `RepositoryModule` 统一用 `@Binds` 完成（PRD 9.2 依赖方向）。
 */
@Module
@InstallIn(SingletonComponent::class)
object CloudModule {

    @Provides
    @Singleton
    fun provideCloudHttpTransport(): CloudHttpTransport = HttpUrlConnectionTransport()

    @Provides
    @Singleton
    fun provideCloudKeyCipher(): CloudKeyCipher = AndroidKeystoreKeyCipher()

    @Provides
    @Singleton
    fun provideCloudApiKeyStore(
        @ApplicationContext context: Context,
        cipher: CloudKeyCipher,
    ): CloudApiKeyStore = EncryptedPreferencesApiKeyStore(context, cipher)
}
