package com.cocwar.next.domain.repository

import com.cocwar.next.domain.capture.ScreenshotRetention
import kotlinx.coroutines.flow.Flow

/**
 * 截图保留期的读写（PRD FR-11.8）。
 *
 * 单独抽一个窄接口：图库与截图工具页只需要「保留期」这一个偏好，
 * 不该为它依赖整个 [com.cocwar.next.core.datastore.SettingsDataStore]，
 * 测试里也就能用一个几行的替身驱动。
 */
interface ScreenshotRetentionSettings {

    /** 当前保留期；从未设置过或存值损坏时发射默认值。 */
    val screenshotRetention: Flow<ScreenshotRetention>

    /** 持久化保留期；返回即代表写入完成。 */
    suspend fun setScreenshotRetention(retention: ScreenshotRetention)
}
