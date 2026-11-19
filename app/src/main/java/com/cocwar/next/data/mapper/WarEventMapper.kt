package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.entity.WarEventEntity
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarType

/**
 * [WarEventEntity] ↔ [WarEvent] 映射（PRD 4.2.1）。
 *
 * - `type` 按 **wire value** 存取（`war` / `league`），绝不落 `Enum.name`（那是 `WAR`，
 *   与 7.2 冻结的备份/CSV 契约不一致）；
 * - 数据库触发器保证取值域合法，映射时若遇到非法值直接 `requireNotNull` 失败，
 *   不做「猜一个默认值」的兜底（PRD 6.8：库内不应存在非法值）。
 */
object WarEventMapper {

    fun toDomain(entity: WarEventEntity): WarEvent = WarEvent(
        id = entity.id,
        externalKey = entity.externalKey,
        name = entity.name,
        type = warType(entity.type),
        round = entity.round,
        clanTotalStars = entity.clanTotalStars,
        clanTotalDestruction = entity.clanTotalDestruction,
        isSample = entity.isSample,
        createdAt = entity.createdAt,
        importedAt = entity.importedAt,
        sourceBatchId = entity.sourceBatchId,
    )

    fun toEntity(event: WarEvent): WarEventEntity = WarEventEntity(
        id = event.id,
        externalKey = event.externalKey,
        name = event.name,
        type = event.type.wireValue,
        round = event.round,
        clanTotalStars = event.clanTotalStars,
        clanTotalDestruction = event.clanTotalDestruction,
        isSample = event.isSample,
        createdAt = event.createdAt,
        importedAt = event.importedAt,
        sourceBatchId = event.sourceBatchId,
    )

    private fun warType(value: String): WarType = requireNotNull(WarType.fromWire(value)) {
        "war_events.type 出现非法取值：$value（PRD 4.2.1 只允许 war / league）"
    }
}
