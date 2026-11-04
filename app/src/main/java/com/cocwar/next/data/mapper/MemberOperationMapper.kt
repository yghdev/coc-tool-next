package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.entity.MemberOperationEntity
import com.cocwar.next.domain.identity.IdentityOperation
import com.cocwar.next.domain.identity.IdentityOperationType

/**
 * [MemberOperationEntity] ↔ [IdentityOperation] 映射（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * `type` 按 **wire value** 存取（`rename` / `merge` / `batchCorrect`），与其它枚举一致；
 * 读到非法值时直接 `requireNotNull` 失败（PRD 6.8：库内不应存在非法值，不猜默认值）。
 */
object MemberOperationMapper {

    fun toDomain(entity: MemberOperationEntity): IdentityOperation = IdentityOperation(
        id = entity.id,
        type = requireNotNull(IdentityOperationType.fromWire(entity.type)) {
            "member_operations.type 出现非法取值：${entity.type}（PRD FR-6.10）"
        },
        sourceMemberId = entity.sourceMemberId,
        sourceName = entity.sourceName,
        targetMemberId = entity.targetMemberId,
        targetName = entity.targetName,
        affectedWarRecords = entity.affectedWarRecords,
        createdAt = entity.createdAt,
    )

    fun toEntity(operation: IdentityOperation): MemberOperationEntity = MemberOperationEntity(
        id = operation.id,
        type = operation.type.wireValue,
        sourceMemberId = operation.sourceMemberId,
        sourceName = operation.sourceName,
        targetMemberId = operation.targetMemberId,
        targetName = operation.targetName,
        affectedWarRecords = operation.affectedWarRecords,
        createdAt = operation.createdAt,
    )
}
