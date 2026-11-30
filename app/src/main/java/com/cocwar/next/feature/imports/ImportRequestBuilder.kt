package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.IdentityMatchGate
import com.cocwar.next.domain.imports.ImportAttackInput
import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitRow
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 预览数据 → 保存请求的唯一折叠点（PRD FR-1.4 / FR-1.5 / FR-1.6 / 4.6.3）。
 *
 * 纯函数、无副作用，方便单测直接断言「保存请求字段」：
 * - 星数 `-1` → `0`；摧毁率 `-1` → `0`；对手序号 `-1` → 丢弃（解析器已转 null）；
 * - 默认槽位由解析器补齐，这里不再增删；
 * - `linkStatus`：唯一命中 / 用户确认 = `confirmed`，同名多候选预选 = `pending`；
 * - `name = null` 交给 Repository 按 SAABBCC 自动取号（PRD 4.3）；
 * - 新成员的 `canonicalName` 用用户确认的名字，`playerName` 仍是消歧后的本场展示名。
 */
internal object ImportRequestBuilder {

    /**
     * 构建保存请求；预览数据必须已通过 `WarType` 槽位校验（解析器保证）。
     *
     * [sourceBatchId] 非空表示「这份 CSV 来自某一批截图」（阶段3B）：随事务写入
     * `war_events.source_batch_id`，之后选择器据此显示「已导入 · 第 N 场」。
     */
    fun build(
        data: ImportPreviewData,
        type: WarType,
        sourceBatchId: String? = null,
    ): ImportCommitRequest =
        ImportCommitRequest(
            type = type,
            createdAt = data.draft.createdAt,
            name = null,
            sourceBatchId = sourceBatchId,
            rows = data.rows.map { row ->
                val identity = row.identity
                ImportCommitRow(
                    rank = row.rank,
                    rawName = row.rawName,
                    playerName = row.playerName,
                    roleSnapshot = roleSnapshotOf(identity, data),
                    totalStars = zeroIfUnclear(row.totalStars),
                    linkStatus = linkStatusOf(identity),
                    identity = identityChoiceOf(identity),
                    attacks = row.attacks.map { attack ->
                        ImportAttackInput(
                            order = attack.order,
                            destruction = zeroIfUnclear(attack.destruction),
                            opponentRank = attack.opponentRank,
                            rawStars = null,
                        )
                    },
                )
            },
        )

    /** `-1`（看不清）在落库前一律归 0（PRD FR-1.4 / RL-4）。 */
    fun zeroIfUnclear(value: Int): Int = if (value < 0) 0 else value

    /**
     * 三档闸门的默认身份选择（PRD FR-1.5 / 4.6.3 / FR-1.10）：
     * - 唯一命中 → 已有成员，已确认；
     * - 同名多候选 / 相似度 ≥ 0.6 → 已有成员，但标「待确认」；
     * - 相似度 0.5–0.6 与无匹配 → 默认新建成员（0.5–0.6 保存前会再确认）。
     */
    fun defaultIdentity(match: ImportRowIdentityMatch, playerName: String): RowIdentityChoice {
        val best = match.bestSuggestion
            ?: return RowIdentityChoice.CreateNew(playerName)
        return when (match.gate) {
            IdentityMatchGate.EXACT_UNIQUE ->
                RowIdentityChoice.UseExisting(best.memberId, best.canonicalName, LinkStatus.CONFIRMED)

            IdentityMatchGate.RETURN_SUSPECTED ->
                RowIdentityChoice.UseExisting(
                    best.memberId,
                    best.canonicalName,
                    LinkStatus.PENDING,
                    returnSuspected = true,
                )

            IdentityMatchGate.EXACT_AMBIGUOUS,
            IdentityMatchGate.FUZZY_AUTO,
            ->
                RowIdentityChoice.UseExisting(best.memberId, best.canonicalName, LinkStatus.PENDING)

            IdentityMatchGate.FUZZY_CONFIRM,
            IdentityMatchGate.NO_MATCH,
            ->
                RowIdentityChoice.CreateNew(playerName)
        }
    }

    /** 0.5–0.6 档且在「新建成员」默认选项上的行（保存前必须逐条确认）。 */
    fun fuzzyConfirmRows(data: ImportPreviewData): List<ImportRowUi> =
        data.rows.filter { row ->
            row.match.gate == IdentityMatchGate.FUZZY_CONFIRM &&
                row.identity is RowIdentityChoice.CreateNew
        }

    private fun linkStatusOf(identity: RowIdentityChoice): LinkStatus = when (identity) {
        is RowIdentityChoice.UseExisting -> identity.linkStatus
        is RowIdentityChoice.CreateNew -> LinkStatus.CONFIRMED
    }

    private fun identityChoiceOf(identity: RowIdentityChoice): ImportIdentityChoice = when (identity) {
        is RowIdentityChoice.UseExisting -> ImportIdentityChoice.Existing(identity.memberId)
        is RowIdentityChoice.CreateNew -> ImportIdentityChoice.New(identity.canonicalName)
    }

    private fun roleSnapshotOf(identity: RowIdentityChoice, data: ImportPreviewData): Role = when (identity) {
        is RowIdentityChoice.UseExisting ->
            data.candidates.firstOrNull { it.memberId == identity.memberId }?.role ?: Role.MEMBER

        is RowIdentityChoice.CreateNew -> Role.MEMBER
    }
}
