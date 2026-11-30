package com.cocwar.next.domain.model

/**
 * 上传行溯源图（PRD FR-7.7，v3.8）。
 *
 * 一条记录对应一张存在本机的压缩长图；[rowCount] 是**实际上传的行数**，
 * 是「源可查」的核心数字——翻这张图，就能看到当初到底把哪些行发给了 OCR。
 */
data class RecognitionTrace(
    val traceId: String,
    /** 来源截图批次；无批次识别为 null。 */
    val batchId: String?,
    val kind: RecognitionTraceKind,
    /** `filesDir/traces/` 下的文件名，不含路径。 */
    val fileName: String,
    /** 长图里拼了多少行 = 实际上传行数。 */
    val rowCount: Int,
    val width: Int,
    val height: Int,
    val bytes: Long,
    val createdAt: Long,
    /** 战报保存后回填；花名册批次恒为 null。 */
    val eventId: String? = null,
) {
    init {
        require(traceId.isNotBlank()) { "traceId 不能为空" }
        require(fileName.isNotBlank()) { "fileName 不能为空" }
        require(rowCount >= 1) { "溯源图至少要有一行：$rowCount" }
        require(width >= 1 && height >= 1) { "溯源图尺寸必须为正：${width}x${height}" }
        require(bytes >= 0) { "字节数不能为负：$bytes" }
        require(createdAt > 0L) { "createdAt 必须是正数毫秒时间戳" }
        require(batchId == null || batchId.isNotBlank()) { "批次 id 不能为空串" }
        require(eventId == null || eventId.isNotBlank()) { "战报 id 不能为空串" }
    }
}

/** 溯源图类型；wire value 与数据库 `kind` 列一致。 */
enum class RecognitionTraceKind(val wire: String) {
    WAR("war"),
    ROSTER("roster"),
    ;

    companion object {
        fun fromWire(value: String?): RecognitionTraceKind =
            entries.firstOrNull { it.wire == value } ?: WAR
    }
}
