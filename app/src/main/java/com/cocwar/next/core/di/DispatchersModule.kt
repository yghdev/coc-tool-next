package com.cocwar.next.core.di

import com.cocwar.next.domain.di.DefaultDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** 调度器 Hilt 绑定：只做装配，不含业务规则（PRD 9.1 / 9.2 依赖方向）。 */
@Module
@InstallIn(SingletonComponent::class)
object DispatchersModule {

    /** 重计算（统计管线 / 状态组装 / 阻塞读）统一走 Default，测试可替换。 */
    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}
