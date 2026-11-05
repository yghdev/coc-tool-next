package com.cocwar.next.domain.cloud

/**
 * 面向 UI 的云端 OCR 服务（M4）。
 *
 * 为什么需要它：
 * - [CloudOcrClient] 需要明文 API Key 才能发请求，但安全设计不允许 UI 读回 Key；
 * - 本接口由 data 层实现，内部从 Android Keystore 加密存储解析 Key 后调用
 *   [CloudOcrClient]，**Key 不经过 ViewModel/Composable/日志**；
 * - feature 层只依赖本接口，既不知道 Key，也不需要知道协议差异。
 *
 * 调用前置条件：profile 已保存、对应 Key 已保存；缺少时返回
 * [CloudErrorKind.NO_API_KEY]，由 UI 引导到设置页填写。
 */
interface CloudOcrService {

    /** 获取模型列表与能力声明；内部解析 Key。 */
    suspend fun fetchModels(profile: CloudProviderProfile): CloudResult<List<CloudModelInfo>>

    /** 最小真实请求探测（1x1 图片）；内部解析 Key。 */
    suspend fun probe(profile: CloudProviderProfile): CloudResult<CloudProbeInfo>

    /** 识别一组图片；内部解析 Key，返回模型原始文本。 */
    suspend fun recognize(
        profile: CloudProviderProfile,
        prompt: String,
        images: List<CloudImage>,
    ): CloudResult<CloudOcrResponse>
}
