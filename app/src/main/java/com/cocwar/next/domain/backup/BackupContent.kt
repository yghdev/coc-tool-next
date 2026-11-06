package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 备份数据模型（PRD 第 7 章冻结契约）。
 *
 * 三张 CSV 的行模型 + meta；列序、空值语义、排序恢复规则全部见 PRD 7.2/7.3/7.7。
 * 这些类型是纯 Kotlin（不依赖 Android/文件系统），编解码与 ZIP 读写由
 * `domain/backup` 下的纯实现完成，data 层只负责「DB ↔ 这些行模型」的映射与事务。
 */

/** events.csv 一行（8 列，PRD 7.2）。 */
data class EventsCsvRow(
    /** 事件ID = `WarEvent.externalKey`（创建时写入、永不修改）。 */
    val eventKey: String,
    val eventName: String,
    val type: WarType,
    /** 轮次：war=0，league=1..7。 */
    val round: Int,
    val clanTotalStars: Int,
    /** 形如 `"87.5%"`；字符串，禁止当数值运算。 */
    val clanTotalDestruction: String,
    val isSample: Boolean,
    /** 业务时间（epoch ms）。 */
    val createdAt: Long,
) {
    init {
        require(eventKey.isNotBlank()) { "事件ID 不能为空" }
        require(eventName.isNotBlank()) { "事件名不能为空" }
        require(clanTotalStars >= 0) { "总星数不能为负" }
        require(createdAt > 0L) { "创建时间必须为正数毫秒时间戳" }
    }
}

/** members.csv 中的一次进攻（列位置由编解码器处理）。 */
data class BackupAttackRow(
    /** 摧毁率 0..100；0 = 空刀占位。 */
    val destruction: Int,
    /** 对手序号；null = 未记录（按对位处理）。 */
    val opponentRank: Int?,
    /** 本次进攻原始星数；null = 不可用/未记录。只展示与校验，不参与求和。 */
    val rawStars: Int?,
)

/**
 * members.csv 一行（14 列，PRD 7.2）。
 *
 * 列序：事件ID,排名,成员名,职位,总星数,进攻1摧毁率,进攻2摧毁率,
 * 进攻1对手序号,进攻2对手序号,成员ID,原始名字,进攻1原始星数,进攻2原始星数,关联状态
 */
data class MembersCsvRow(
    /** 事件ID = externalKey。 */
    val eventKey: String,
    val rank: Int,
    /** 本场展示名（消歧后），即 `WarMember.playerName`。 */
    val playerName: String,
    /** 当场职位快照（wire value）。 */
    val role: Role,
    /** 有效贡献星数（游戏显示值）。 */
    val totalStars: Int,
    /** 第 1 刀；null = 该类型没有该槽位（例如联赛只有 1 刀）。 */
    val attack1: BackupAttackRow?,
    /** 第 2 刀；war 必有占位（空刀 destruction=0），league 为 null。 */
    val attack2: BackupAttackRow?,
    /** 成员身份的稳定键（`Member.key`）；缺列时为 null（旧备份兜底）。 */
    val memberKey: String?,
    /** 原始名字（未经消歧）；缺列时按 7.2 兜底规则处理。 */
    val rawName: String?,
    /** 身份关联状态；缺省按 confirmed（PRD 7.2）。 */
    val linkStatus: LinkStatus,
) {
    init {
        require(eventKey.isNotBlank()) { "成员行的事件ID 不能为空" }
        require(rank >= 1) { "排名必须 ≥ 1" }
        require(playerName.isNotBlank()) { "成员名不能为空" }
        require(totalStars >= 0) { "总星数不能为负" }
    }
}

/** roster.csv 一行（6 列，PRD 7.2）。 */
data class RosterCsvRow(
    /** 昵称 = `Member.canonicalName`。 */
    val nickname: String,
    val role: Role,
    /** 在册标记（1/0）；0 的行不还原为 RosterEntry（历史在册快照）。 */
    val inRoster: Boolean,
    /** 入册时间；null = 未知，不猜。 */
    val joinedAt: Long?,
    /** 成员身份稳定键；缺列时按昵称匹配（旧备份兜底）。 */
    val memberKey: String?,
    /** 花名册同级排序；缺列时按文件行序 1..N 生成。 */
    val sortOrder: Int?,
) {
    init {
        require(nickname.isNotBlank()) { "昵称不能为空" }
        require(joinedAt == null || joinedAt > 0L) { "加入时间必须为正数毫秒时间戳或 null" }
        require(sortOrder == null || sortOrder >= 0) { "排序不能为负" }
    }
}

/** meta.json 的诊断字段（PRD 7.3）。全部可缺省；缺失/损坏时 meta = null，不影响导入。 */
data class BackupCounts(
    val events: Int,
    val members: Int,
    val roster: Int,
)

data class BackupMeta(
    val formatVersion: Int = 1,
    val app: String? = null,
    val appVersion: String? = null,
    val exportedAt: Long? = null,
    val counts: BackupCounts? = null,
    /** 规范化内容指纹 SHA-256（7.7），只用于判断「是否相同」，不参与还原决策。 */
    val logicalHash: String? = null,
)

/**
 * 整份备份（内存形态）；三张 CSV 由同一个 ZIP 读取得到。
 *
 * 允许 events 为空：**空库导出**是合法操作（PRD 7.1「events.csv 必需；空库时只有表头」），
 * 此时写成四文件只有表头。但**导入**时空 events.csv 必须被拒绝
 * （PRD FR-8.2「备份中未包含任何战报数据」）——该判断由 BackupReader 返回
 * EMPTY_EVENTS_CSV 保证，不在本模型重复约束。
 */
/** 迁移时被整场跳过的战报（PRD 第 10 章：异常数据不阻断导入，但要如实告知）。 */
data class SkippedEvent(
    val eventKey: String,
    val eventName: String?,
    val reason: String,
)

data class BackupContent(
    val events: List<EventsCsvRow>,
    val members: List<MembersCsvRow>,
    val roster: List<RosterCsvRow>,
    val meta: BackupMeta? = null,
    /** meta.formatVersion 高于当前支持版本时的显著提示（PRD 7.3：仍尝试导入）。 */
    val formatVersionWarning: String? = null,
    /** 迁移时做过的规范化（轮次重排 / 排名重排），导入后展示给用户。 */
    val repairs: List<BackupRepair> = emptyList(),
    /** 因数据异常被整场跳过的战报；非空时导入前必须让用户确认。 */
    val skippedEvents: List<SkippedEvent> = emptyList(),
) {
    init {
        require(events.map { it.eventKey }.distinct().size == events.size) {
            "事件ID 必须唯一"
        }
    }

    val counts: BackupCounts
        get() = BackupCounts(events = events.size, members = members.size, roster = roster.size)
}

/** 当前备份格式版本；字段只能追加，不得改名/改序/改语义（PRD 7.2）。 */
const val CURRENT_BACKUP_FORMAT_VERSION: Int = 1

enum class BackupFailureReason {
    NOT_ZIP,
    ZIP_TOO_LARGE,
    MISSING_EVENTS_CSV,
    DUPLICATE_ENTRY,
    INVALID_CSV,
    EMPTY_EVENTS_CSV,
    IO_ERROR,
}

/** 读取/解析备份的结果：要么完整内容（可带 warning），要么失败且不动本地数据。 */
sealed interface BackupParseOutcome {
    data class Success(
        val content: BackupContent,
        val warnings: List<String> = emptyList(),
    ) : BackupParseOutcome

    data class Failure(
        val reason: BackupFailureReason,
        val message: String,
    ) : BackupParseOutcome
}

/** 导出结果（用于提示与 FR-8.6 备份提醒的记录）。 */
data class BackupExportResult(
    val eventCount: Int,
    val memberRowCount: Int,
    val rosterCount: Int,
    val logicalHash: String,
    val exportedAt: Long,
)

/** 预览中单个冲突场次的业务摘要（让用户看清差异再决定是否采用备份）。 */
data class BackupEventSummary(
    val type: WarType,
    val createdAt: Long,
    val clanTotalStars: Int,
    val memberCount: Int,
)

/** 冲突场次：默认保留本机，用户可逐条切换为「采用备份」。 */
data class BackupEventConflict(
    val externalKey: String,
    val eventName: String,
    val local: BackupEventSummary,
    val backup: BackupEventSummary,
)

/** 导入预览（PRD FR-8.2：新增 N / 相同 M / 冲突 K / 花名册新增 X）。 */
data class BackupImportPreview(
    val newEventCount: Int,
    val sameEventCount: Int,
    val conflicts: List<BackupEventConflict>,
    val newMemberCount: Int,
    val newRosterEntryCount: Int,
    val warnings: List<String> = emptyList(),
) {
    val hasConflicts: Boolean get() = conflicts.isNotEmpty()
}

/** 导入结果（写入后统计；用于 Snackbar 与核对）。 */
data class BackupImportResult(
    val insertedEvents: Int,
    val skippedSameEvents: Int,
    val adoptedConflictEvents: Int,
    val keptLocalConflictEvents: Int,
    val createdMembers: Int,
    val createdRosterEntries: Int,
    /** 导入前自动备份的文件名；空库导入时为 null（PRD FR-8.3）。 */
    val autoBackupFileName: String?,
)

/** 危险操作前自动备份的文件信息。 */
data class AutoBackupInfo(
    val fileName: String,
    val eventCount: Int,
    val createdAt: Long,
)
