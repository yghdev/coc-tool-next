package com.cocwar.next.domain.imports

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 导入通道产出的唯一中间契约（PRD FR-1.1 / FR-7.5）。
 *
 * 五段式「通道 → 解析 → 预览 → 确认 → 保存」里，**预览与保存只认本类型**，
 * 不得出现 `if (source == X)` 之类分支：v3.4 起导入只有 CSV 文本/文件两个通道。
 *
 * 注意：`-1` 是**输入态标记**（「看不清」），不是业务数据；保存前由预览层归零，
 * 库内永不出现负值（PRD FR-1.4 / RL-4）。
 */
data class ImportDraft(
    /** 事件类型；预览页可切换（PRD FR-1.8），切换后应重新解析槽位。 */
    val type: WarType,
    /** 业务时间（epoch ms）；默认取导入开始时刻，预览可改。 */
    val createdAt: Long,
    /** 成员行，按导入行序 = `rank` 升序。 */
    val rows: List<ImportDraftRow>,
    /** 非阻断提示（如数值超范围、行数可疑）。 */
    val warnings: List<String> = emptyList(),
    /** 本份草稿中「看不清」的单元格数量（星数 / 摧毁率 / 对手序号 各算一处）。 */
    val unclearCellCount: Int = 0,
) {
    init {
        require(rows.isNotEmpty()) { "ImportDraft 至少要有一行成员" }
        require(rows.map { it.rank }.distinct().size == rows.size) {
            "ImportDraft 的 rank 必须唯一：${rows.map { it.rank }}"
        }
        require(rows.all { it.rank in 1..rows.size }) {
            "ImportDraft 的 rank 必须是 1..N 连续行序：${rows.map { it.rank }}"
        }
        require(warnings.size <= 200) { "提示信息过多，疑似解析异常" }
    }
}

/** 草稿中的一名成员（未落库）。 */
data class ImportDraftRow(
    /** 截图/CSV 行序，即 `WarMember.rank`。 */
    val rank: Int,
    /** 原始名字，一字不改；预览改的是 playerName（PRD 4.6）。 */
    val rawName: String,
    /** 游戏显示的有效贡献星数；`-1` = 看不清。 */
    val totalStars: Int,
    /** 进攻槽位；部落战 2 个、联赛 1 个，缺失槽位由解析器补 `destruction = 0` 占位。 */
    val attacks: List<ImportDraftAttack>,
) {
    init {
        require(rank >= 1) { "rank 必须 ≥ 1：$rank" }
        require(rawName.isNotBlank()) { "rawName 不能为空" }
        require(totalStars == -1 || totalStars in 0..6) { "总星数必须为 0..6 或 -1：$totalStars" }
        require(attacks.map { it.order }.distinct().size == attacks.size) {
            "同一成员的进攻 order 必须唯一：${attacks.map { it.order }}"
        }
    }
}

/** 草稿中的一次进攻。 */
data class ImportDraftAttack(
    /** 第几次进攻：部落战 1..2，联赛 1。 */
    val order: Int,
    /** 摧毁率；`-1` = 看不清。= 0 表示空刀占位。 */
    val destruction: Int,
    /** 对手序号；null = 未记录（按对位处理）。 */
    val opponentRank: Int?,
    /** 本次进攻原始星数；CSV 通道拿不到，固定 null。 */
    val rawStars: Int? = null,
) {
    init {
        require(order in 1..2) { "进攻序号必须为 1..2：$order" }
        require(destruction == -1 || destruction in 0..100) {
            "摧毁率必须为 0..100 或 -1：$destruction"
        }
        require(opponentRank == null || opponentRank in 1..50) {
            "对手序号必须为 1..50 或 null：$opponentRank"
        }
        require(rawStars == null || rawStars in 0..3) { "原始星数必须为 0..3 或 null：$rawStars" }
    }
}

enum class ImportIssueSeverity { ERROR, WARNING }

/** 解析阶段的提示/错误；错误存在时 [ImportParseResult.draft] 必须为 null。 */
data class ImportParseIssue(
    val severity: ImportIssueSeverity,
    val message: String,
    /** 1-based 输入行号；全局问题为 null。 */
    val rowNumber: Int? = null,
)

/** 解析结果：要么给出完整草稿（可带 warning），要么失败且不产出半份数据（PRD FR-1.3/7.5）。 */
data class ImportParseResult(
    val draft: ImportDraft?,
    val issues: List<ImportParseIssue> = emptyList(),
) {
    init {
        require(!(draft == null && issues.none { it.severity == ImportIssueSeverity.ERROR })) {
            "解析失败必须给出至少一条 ERROR"
        }
        require(!(draft != null && issues.any { it.severity == ImportIssueSeverity.ERROR })) {
            "解析成功时不能再带 ERROR"
        }
    }

    val hasErrors: Boolean get() = issues.any { it.severity == ImportIssueSeverity.ERROR }
    val warnings: List<ImportParseIssue> get() = issues.filter { it.severity == ImportIssueSeverity.WARNING }
}

/**
 * 解析器契约（PRD FR-1.1：唯一契约、可替换层）。
 *
 * 实现必须是纯函数：不碰 UI、不碰数据库、不读偏好；相同输入永远得到相同输出。
 * 只有 CSV 文本解析这一条输入；任何来源都必须先变成 CSV 文本再走这里。
 */
interface ImportParser {
    fun parse(csvText: String, type: WarType, createdAt: Long): ImportParseResult
}

/**
 * 导入页「提示词」入口的上下文（PRD FR-1.9 / FR-9.1 / FR-9.2）。
 *
 * 只依赖在册名单与赛事类型，纯字符串拼装，不接触数据库。
 */
data class ImportPromptContext(
    val type: WarType,
    val rosterNames: List<String>,
) {
    init {
        require(rosterNames.size <= 60) { "提示词名单最多注入 60 个名字（PRD FR-9.3）" }
    }

    /** 解析器匹配前需要的成员候选画像（由 MemberRepository 提供）。 */
    val memberCount: Int get() = rosterNames.size
}

/** 成员候选画像（成员身份 + 在册信息），供相似度匹配使用（PRD FR-1.5）。 */
data class MemberCandidateProfile(
    val memberId: Long,
    val canonicalName: String,
    val inRoster: Boolean,
    /** 在册时的 sortOrder；离队为 null。 */
    val sortOrder: Int?,
    /** 在册时的当前职位；离队为 null。 */
    val role: Role?,
)

/** 三档闸门（PRD FR-1.5：阈值是产品行为，不得擅自调整）。 */
enum class IdentityMatchGate {
    /** 原始名与某个 canonicalName 完全相等且唯一且在册：高置信自动关联（confirmed）。 */
    EXACT_UNIQUE,

    /** 精确/模糊命中一个已离队身份：疑似旧成员回归（pending，必须用户确认）。 */
    RETURN_SUSPECTED,

    /** 原始名命中多个同名身份：按出现顺序预选（pending，待确认）。 */
    EXACT_AMBIGUOUS,

    /** 相似度 ≥ 0.6：默认采纳建议，但不静默确认（pending）。 */
    FUZZY_AUTO,

    /** 相似度 0.5–0.6：保存前必须弹确认，默认「是新成员」。 */
    FUZZY_CONFIRM,

    /** < 0.5 或无候选：直接作为新成员（confirmed）。 */
    NO_MATCH,
}

/** 一个候选建议。 */
data class MemberSuggestion(
    val memberId: Long,
    val canonicalName: String,
    val similarity: Double,
    val inRoster: Boolean,
) {
    init {
        require(similarity in 0.0..1.0) { "相似度必须在 0..1：$similarity" }
    }
}

/** 一行的身份匹配结果（纯函数产出；预览页据此给默认选择与「另有 N 个相近候选」提示）。 */
data class ImportRowIdentityMatch(
    val rowIndex: Int,
    val rawName: String,
    val gate: IdentityMatchGate,
    /** 按优先级排序的候选（在册优先、同分取 sortOrder 小者）。 */
    val suggestions: List<MemberSuggestion>,
    /** 默认选中的建议；NO_MATCH 时为 null。 */
    val bestSuggestion: MemberSuggestion?,
    /** 默认关联时应写入的 linkStatus：只有 EXACT_UNIQUE / 新建身份是 confirmed。 */
    val recommendedLinkStatus: com.cocwar.next.domain.model.LinkStatus,
    /** 除最佳候选外，相似度 ≥ 0.5 的候选数量（用于「另有 N 个相近候选」）。 */
    val alternativeCandidateCount: Int,
) {
    init {
        require(rowIndex >= 0) { "rowIndex 不能为负：$rowIndex" }
        require(rawName.isNotBlank()) { "rawName 不能为空" }
        require(bestSuggestion == null || suggestions.any { it.memberId == bestSuggestion.memberId }) {
            "bestSuggestion 必须在 suggestions 里"
        }
    }
}
