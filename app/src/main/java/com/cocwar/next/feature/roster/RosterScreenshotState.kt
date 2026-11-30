package com.cocwar.next.feature.roster

/** 图库里可用于花名册识别的一批截图。 */
data class RosterScreenshotBatch(
    val groupId: String,
    val frames: List<String>,
    val capturedAtMillis: Long,
) {
    val count: Int get() = frames.size
}

/** 花名册截图识别状态；null = 不在识别。 */
sealed interface RosterRecognitionUi {
    data class Running(val done: Int, val total: Int, val resumed: Boolean = false) : RosterRecognitionUi
    data class Failed(val message: String) : RosterRecognitionUi
}

data class RosterScreenshotUiState(
    val pickerVisible: Boolean = false,
    val batches: List<RosterScreenshotBatch> = emptyList(),
    val recognition: RosterRecognitionUi? = null,
    val error: String? = null,
    /** 识别完成后交给花名册批量更新链路的一次性文本。 */
    val recognizedText: String? = null,
    /** 识别来源批次 id；应用成功后用于标记该截图批次已更新。 */
    val recognizedBatchId: String? = null,
)