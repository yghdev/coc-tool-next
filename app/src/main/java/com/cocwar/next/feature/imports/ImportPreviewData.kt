package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.LinkStatus

/**
 * 预览态的全部数据（渲染所需即全部所需，界面不另算）。
 *
 * - [draft] 是解析器产出的唯一契约（PRD FR-1.1），`-1` 原样保留到保存时才归零；
 * - [rows] 是逐行的身份选择，保存时折叠成 `ImportCommitRequest`；
 * - [candidates] 是身份弹层的候选来源（含已离队标记）；
 * - [fuzzyConfirm] 非空时表示「保存前确认」弹层打开（0.5–0.6 档，FR-1.5）。
 */
data class ImportPreviewData(
    val draft: ImportDraft,
    val rows: List<ImportRowUi>,
    val candidates: List<MemberCandidateProfile>,
    val warnings: List<String>,
    /** 看不清（`-1`）的单元格数量，保存时按 0 / 未记录处理（FR-1.4）。 */
    val unclearCount: Int,
    /** 该自然月联赛已满 7 场时禁止保存（FR-1.6 / FR-1.8）。 */
    val leagueFull: Boolean,
    /** 保存后自动取名的预览（标准名 →「第 N 场」）；取不到为 null。 */
    val nextNameHint: String?,
    val fuzzyConfirm: FuzzyConfirmUi? = null,
    /** 重复导入候选（FR-1.7）：非空时显示「可能重复」确认弹层，确认后才继续保存。 */
    val duplicateWarning: DuplicateWarningUi? = null,
    val saveFailure: ImportFailure? = null,
)

/** 重复导入提示数据（FR-1.7）。 */
data class DuplicateWarningUi(
    val eventId: String,
    val eventName: String,
    val overlapPercent: Int,
)

/** 预览表的一行：草稿行 + 消歧后的展示名 + 身份选择。 */
data class ImportRowUi(
    val rank: Int,
    /** 原始名字，一字不改（PRD 4.6.1）。 */
    val rawName: String,
    /** 本场消歧后的展示名（同场唯一）。 */
    val playerName: String,
    /** 有效贡献星数；`-1` = 看不清。 */
    val totalStars: Int,
    val attacks: List<ImportAttackRowUi>,
    val match: ImportRowIdentityMatch,
    val identity: RowIdentityChoice,
)

/** 预览表里的一次进攻。 */
data class ImportAttackRowUi(
    val order: Int,
    /** 摧毁率；`-1` = 看不清，`0` = 空刀占位。 */
    val destruction: Int,
    /** 对手序号；null = 未记录。 */
    val opponentRank: Int?,
)

/** 一行的身份选择（PRD FR-1.5 三种处理 + FR-1.10 确认状态）。 */
sealed interface RowIdentityChoice {

    /** 关联到已有成员身份。 */
    data class UseExisting(
        val memberId: Long,
        val memberName: String,
        val linkStatus: LinkStatus,
        /** 该身份当前不在花名册：疑似旧成员回归，需用户确认。 */
        val returnSuspected: Boolean = false,
    ) : RowIdentityChoice

    /** 新建成员身份；[canonicalName] 允许用户改名。 */
    data class CreateNew(val canonicalName: String) : RowIdentityChoice
}

/** 保存前确认弹层的数据（0.5–0.6 档，逐条确认）。 */
data class FuzzyConfirmUi(val rows: List<FuzzyConfirmRowUi>)

/** 一条需要确认的相似名字。 */
data class FuzzyConfirmRowUi(
    val rank: Int,
    val rawName: String,
    val playerName: String,
    val suggestionName: String,
    val suggestionMemberId: Long,
)

/** 提示词弹层状态（PRD FR-1.9 / 9.1 / 9.2）。 */
data class ImportPromptUi(
    val kind: PromptKind,
    val text: String,
    val injectedCount: Int,
    val loading: Boolean = false,
)

/** 两种提示词。 */
enum class PromptKind { WAR_REPORT, ROSTER }
