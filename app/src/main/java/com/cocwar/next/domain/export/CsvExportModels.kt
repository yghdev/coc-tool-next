package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * M5 CSV 导出领域契约（PRD FR-3.6 / FR-8.4）。
 *
 * 与备份 ZIP 严格分开：
 * - 这里是**给人看 / 给 Excel 看**的 11 列宽表，不承诺可导回；
 * - 数据来源由 [CsvExportRepository] 提供，格式化由 domain 纯函数完成；
 * - UI 只负责把格式化结果写到用户选择的位置或剪贴板，不直接查 DAO。
 */
data class CsvExportAttack(
    val destruction: Int,
    val opponentRank: Int?,
) {
    init {
        require(destruction in -1..100) { "摧毁率必须在 -1..100：$destruction" }
        require(opponentRank == null || opponentRank in 1..50) {
            "对手序号必须在 1..50 或 null：$opponentRank"
        }
    }
}

data class CsvExportMember(
    val rank: Int,
    val name: String,
    val role: Role,
    val totalStars: Int,
    val attacks: List<CsvExportAttack>,
) {
    init {
        require(rank in 1..100) { "排名必须在 1..100：$rank" }
        require(name.isNotBlank()) { "成员名不能为空" }
        require(totalStars in -1..6) { "总星数必须在 -1..6：$totalStars" }
        require(attacks.size <= 2) { "最多两次进攻：${attacks.size}" }
    }
}

data class CsvExportEvent(
    val id: String,
    val name: String,
    val type: WarType,
    val createdAt: Long,
    val members: List<CsvExportMember>,
) {
    init {
        require(id.isNotBlank()) { "事件 id 不能为空" }
        require(name.isNotBlank()) { "事件名称不能为空" }
        require(createdAt >= 0) { "创建时间不能为负" }
    }
}

/**
 * 导出数据读取契约（只读）。
 *
 * - [loadAllEvents] 全量导出：事件按创建时间升序，场内按 rank 升序；
 * - [loadEvent] 单场导出：不存在返回 null；
 * - 实现负责把 Room Entity 映射为领域导出模型，UI 不感知表结构。
 */
interface CsvExportRepository {
    suspend fun loadAllEvents(): List<CsvExportEvent>
    suspend fun loadEvent(eventId: String): CsvExportEvent?
}
