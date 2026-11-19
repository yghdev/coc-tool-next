package com.cocwar.next.core.platform.ocr

import com.cocwar.next.domain.repository.RosterRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * 组合函数里取 OCR 能力的入口（与 [com.cocwar.next.core.platform.PlatformEntryPoint] 同法）。
 *
 * 识别协作者在导入页组合时创建，不需要为它建一个 Hilt 注入的 ViewModel；
 * 从 SingletonComponent 取同一批单例，依赖图仍然只有一处。
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface OcrEntryPoint {
    fun ocrEngine(): OcrEngine
    fun rosterRepository(): RosterRepository
}
