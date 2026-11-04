package com.cocwar.next.domain.identity

import com.cocwar.next.domain.model.Member

/**
 * 成员身份管理领域模型（PRD FR-6.6 / 6.7 / 6.10）。
 *
 * 纯数据 + 纯校验；所有历史 `rawName` / `playerName` 永不改动，
 * 改名只改 `Member.canonicalName`，合并只改 `WarMember.memberId` 与在册归属。
 */

enum class IdentityOperationType(val wireValue: String) {
    RENAME("rename"),
    MERGE("merge"),
    BATCH_CORRECT("batchCorrect"),
    ;

    companion object {
        fun fromWire(value: String): IdentityOperationType? =
            entries.firstOrNull { it.wireValue == value }
    }
}

/**
 * 一条成员操作记录（FR-6.7 第 4 步 / FR-6.10 只读历史）。
 * 不建外键：合并会删除 source Member，记录必须保留当时的名字快照。
 */
data class IdentityOperation(
    val id: Long = 0L,
    val type: IdentityOperationType,
    val sourceMemberId: Long?,
    val sourceName: String,
    val targetMemberId: Long?,
    val targetName: String,
    val affectedWarRecords: Int,
    val createdAt: Long,
) {
    init {
        require(sourceMemberId == null || sourceMemberId > 0L)
        require(targetMemberId == null || targetMemberId > 0L)
        require(sourceName.isNotBlank())
        require(targetName.isNotBlank())
        require(affectedWarRecords >= 0)
        require(createdAt > 0L)
    }
}

/** 待确认的参战记录（FR-6.10 待确认清单）。 */
data class PendingIdentityRecord(
    val warMemberId: Long,
    val eventId: String,
    val eventName: String,
    val eventCreatedAt: Long,
    val rank: Int,
    /** 当时这场里的展示名（历史快照，不随全局改名变化）。 */
    val playerName: String,
    /** 当前关联的 Member；理论上不应为空，防御性可空。 */
    val memberId: Long?,
    val memberName: String?,
) {
    init {
        require(warMemberId > 0L)
        require(eventId.isNotBlank())
        require(rank >= 1)
        require(playerName.isNotBlank())
    }
}

/** 改名/合并影响面；UI 二次确认必须逐项展示（FR-8.8）。 */
data class MemberOperationImpact(
    val member: Member,
    val inRoster: Boolean,
    val warRecordCount: Int,
    val pendingRecordCount: Int,
) {
    init {
        require(warRecordCount >= 0)
        require(pendingRecordCount >= 0)
    }
}

/** 合并影响面：source 的全部参战记录将改挂到 target。 */
data class MergeImpact(
    val source: Member,
    val target: Member,
    val sourceWarRecordCount: Int,
    val targetWarRecordCount: Int,
    val sourceInRoster: Boolean,
    val targetInRoster: Boolean,
    /** 两者同时出现的场次名；非空即禁止合并（PRD FR-6.7）。 */
    val coOccurringEventNames: List<String> = emptyList(),
) {
    init {
        require(source.id != target.id) { "source 与 target 必须是两个不同身份" }
        require(sourceWarRecordCount >= 0 && targetWarRecordCount >= 0)
    }
}

/** 合并后保留哪条在册记录；仅当两者都在册时需要用户显式选择。 */
enum class KeepRoster { TARGET, SOURCE }

sealed interface RenameValidation {
    data class Ready(val impact: MemberOperationImpact, val newName: String) : RenameValidation
    data object MemberNotFound : RenameValidation
    data object EmptyName : RenameValidation
    data object UnchangedName : RenameValidation
    data class NameOccupied(val name: String) : RenameValidation
}

sealed interface MergeValidation {
    data class Ready(val impact: MergeImpact, val keepRosterOf: KeepRoster?) : MergeValidation
    data object SameMember : MergeValidation
    data object SourceNotFound : MergeValidation
    data object TargetNotFound : MergeValidation
    data class CoOccurred(val eventNames: List<String>) : MergeValidation
    data object RosterChoiceRequired : MergeValidation
}

/** 疑似同一人的身份对（FR-6.10 合并建议）。 */
data class MergeSuggestion(
    val first: Member,
    val second: Member,
    val similarity: Double,
) {
    init {
        require(first.id != second.id)
        require(similarity in 0.0..1.0)
    }
}

/** 合并建议计算输入：每个身份出现过的战报 id 集合。 */
data class MemberEventHistory(
    val member: Member,
    val eventIds: Set<String>,
)

data class RenameResult(val member: Member)

data class MergeResult(
    val target: Member,
    val transferredWarRecords: Int,
)

data class PendingCorrectionResult(
    val correctedCount: Int,
    val skippedCount: Int,
)
