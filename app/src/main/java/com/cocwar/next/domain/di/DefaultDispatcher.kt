package com.cocwar.next.domain.di

import javax.inject.Qualifier

/**
 * 标注「后台重计算」调度器：生产环境绑定 [kotlinx.coroutines.Dispatchers.Default]；
 * 单元测试可替换为测试调度器，让 Flow 上游与收集同处一个可控队列，
 * 避免真实线程池在测试 resetMain 之后继续触碰 Main 引发未捕获异常。
 */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class DefaultDispatcher
