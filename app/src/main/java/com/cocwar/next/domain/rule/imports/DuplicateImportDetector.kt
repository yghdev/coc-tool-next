package com.cocwar.next.domain.rule.imports

import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.WarType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 重复导入候选（PRD FR-1.7）。 */
data class ImportDuplicateCandidate(
    val eventId: String,
    val eventName: String,
    /** 成员原始名集合重合度 0..1。 */
    val overlap: Double,
) {
    init {
        require(eventId.isNotBlank())
        require(eventName.isNotBlank())
        require(overlap in 0.0..1.0) { "重合度必须在 0..1：$overlap" }
    }
}

/**
 * 重复导入检测（PRD FR-1.7）。
 *
 * 判据（三条同时满足）：
 * 1. 同 `type`；
 * 2. 同 `createdAt`（UTC+8 自然日，精确到日）；
 * 3. 成员原始名集合重合度 ≥ 80%。
 *
 * 重合度采用 Jaccard：`|A∩B| / |A∪B|`；空集合按 0 处理。
 * 与 FR-8.2 的区别：本检测只负责在「新建战报」前提示；不改变保存接口的幂等语义。
 */
object DuplicateImportDetector {

    /** 产品阈值，不得随意调整（PRD FR-1.7）。 */
    const val OVERLAP_THRESHOLD: Double = 0.8

    val OFFSET: ZoneOffset = ZoneOffset.ofHours(8)

    /**
     * 返回相似度最高的候选；没有候选返回 null。
     *
     * @param memberRawNames 本次导入草稿的成员原始名（可重复，内部去重）
     * @param existing 同类型、同日的已有战报签名（调用方已过滤）
     */
    fun detect(
        type: WarType,
        createdAt: Long,
        memberRawNames: List<String>,
        existing: List<EventSignature>,
    ): ImportDuplicateCandidate? {
        val names = memberRawNames.filter { it.isNotBlank() }.toSet()
        val sameDay = existing
            .filter { it.type == type && isSameDayUtc8(it.createdAt, createdAt) }
            .map { signature ->
                ImportDuplicateCandidate(
                    eventId = signature.eventId,
                    eventName = signature.eventName,
                    overlap = overlap(names, signature.memberRawNames),
                )
            }
            .filter { it.overlap >= OVERLAP_THRESHOLD }
        // 相似度优先；并列取创建时间更早的场次（更可能是「重复导入的那一场」）。
        return sameDay
            .sortedWith(compareByDescending<ImportDuplicateCandidate> { it.overlap }
                .thenBy { candidate -> existing.first { it.eventId == candidate.eventId }.createdAt })
            .firstOrNull()
    }

    /** 成员名集合重合度（Jaccard）。 */
    fun overlap(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.count { it in b }
        val union = a.size + b.size - intersection
        return if (union == 0) 0.0 else intersection.toDouble() / union
    }

    /** 两个时间戳是否落在同一个东八区自然日。 */
    fun isSameDayUtc8(firstEpochMillis: Long, secondEpochMillis: Long): Boolean =
        dayOf(firstEpochMillis) == dayOf(secondEpochMillis)

    /** 东八区自然日（固定 UTC+8，不读设备时区，PRD 6.10）。 */
    fun dayOf(epochMillis: Long): LocalDate =
        Instant.ofEpochMilli(epochMillis).atOffset(OFFSET).toLocalDate()
}
