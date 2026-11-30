package com.cocwar.next.core.platform

import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * 组合函数里取平台能力的入口（Hilt 官方支持的做法）。
 *
 * 有些能力（分享、启动游戏）是「一次性的界面动作」，只为它建一个 ViewModel
 * 反而更重；通过 EntryPoint 从 SingletonComponent 取同一个实例，
 * 既保持依赖注入、又不引入无状态 ViewModel。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface PlatformEntryPoint {
    fun shareGateway(): ShareGateway
    fun screenshotGallery(): com.cocwar.next.core.platform.capture.ScreenshotGallery
    fun gameLauncher(): GameLauncher
    fun screenshotIndexRepository(): com.cocwar.next.domain.repository.ScreenshotIndexRepository

    /** 截图保留期等界面偏好直接走 DataStore，不为一行设置建 ViewModel（PRD FR-11.8）。 */
    fun settingsDataStore(): com.cocwar.next.core.datastore.SettingsDataStore

    /** 图库与截图工具页只需要保留期这一项偏好（窄接口）。 */
    fun screenshotRetentionSettings(): com.cocwar.next.domain.repository.ScreenshotRetentionSettings
}
