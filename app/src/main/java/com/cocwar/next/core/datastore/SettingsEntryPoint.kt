package com.cocwar.next.core.datastore

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * 组合函数里取 UI 偏好的入口（Hilt 官方支持的做法）。
 *
 * 战报页「去截屏」（PRD FR-11.6）需要在点击时读「是否问过通知权限」这类
 * 一次性偏好；为它单独建一个 ViewModel 反而更重。通过 EntryPoint 取同一个
 * 单例，既保持依赖注入、又不引入无状态 ViewModel。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface SettingsEntryPoint {
    fun settingsDataStore(): SettingsDataStore
}
