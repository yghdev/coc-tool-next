package com.cocwar.next.core.platform

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 平台能力绑定：接口在 domain/UI 侧使用，Android 实现在 core/platform。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class PlatformModule {

    @Binds
    @Singleton
    abstract fun bindGameLauncher(implementation: AndroidGameLauncher): GameLauncher

    @Binds
    @Singleton
    abstract fun bindShareGateway(implementation: AndroidShareGateway): ShareGateway
}
