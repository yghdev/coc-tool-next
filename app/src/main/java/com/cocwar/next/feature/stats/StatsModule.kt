package com.cocwar.next.feature.stats

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 统计筛选的依赖绑定：ViewModel 只依赖 [StatsFilterGateway] 抽象。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class StatsModule {

    @Binds
    @Singleton
    abstract fun bindStatsFilterGateway(implementation: StatsFilterStore): StatsFilterGateway
}
