package com.cocwar.next.feature.imports

import com.cocwar.next.domain.imports.ImportDraft
import com.cocwar.next.domain.imports.ImportRowIdentityMatch
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.naming.WarNameFormatter
import com.cocwar.next.domain.rule.naming.WarNaming
import com.cocwar.next.domain.rule.scope.YearMonth

/**
 * 解析结果 → 预览数据的纯组装逻辑（PRD FR-1.5 / FR-1.8）。
 *
 * 抽出来是为了让 ViewModel 只管「什么时候算」，这里只管「怎么算」，
 * 并且可以单独用 JVM 测试断言行级数据与自动取名预告。
 */
internal object ImportPreviewAssembler {

    /**
     * 逐行组装：草稿行 + 消歧展示名 + 身份匹配结果 + 默认选择。
     *
     * 切类型重新解析时用 [previous] 保留同名行的手动身份选择（用户改过的不丢）。
     */
    fun buildRows(
        draft: ImportDraft,
        playerNames: List<String>,
        matches: List<ImportRowIdentityMatch>,
        previous: ImportPreviewData?,
    ): List<ImportRowUi> {
        val previousChoices = previous?.rows
            ?.associate { it.rank to (it.rawName to it.identity) }
            .orEmpty()
        return draft.rows.mapIndexed { index, draftRow ->
            val match = matches[index]
            val preserved = previousChoices[draftRow.rank]
                ?.takeIf { (rawName, _) -> rawName == draftRow.rawName }
                ?.second
            ImportRowUi(
                rank = draftRow.rank,
                rawName = draftRow.rawName,
                playerName = playerNames[index],
                totalStars = draftRow.totalStars,
                attacks = draftRow.attacks.map {
                    ImportAttackRowUi(it.order, it.destruction, it.opponentRank)
                },
                match = match,
                identity = preserved ?: ImportRequestBuilder.defaultIdentity(match, playerNames[index]),
            )
        }
    }

    /**
     * FR-1.8：切类型后要在新类型的序列里重新取号；这里只做展示预告，真正取号在保存事务内。
     * 返回标准名的展示形态（如「第 4 场」），取不到（序号用尽 / 联赛已满）返回 null。
     */
    fun nextNameHint(
        type: WarType,
        month: YearMonth,
        existingNames: List<String>,
        leagueCount: Int,
    ): String? = when (type) {
        WarType.WAR -> {
            val sequence = WarNaming.nextWarSequence(existingNames, month.year, month.month)
            if (sequence > WarNaming.WAR_MAX_SEQUENCE) {
                null
            } else {
                WarNameFormatter.displayName(WarNaming.format(month.year, month.month, sequence, type))
            }
        }
        WarType.LEAGUE -> {
            if (leagueCount >= WarNaming.LEAGUE_MAX_SEQUENCE) {
                null
            } else {
                WarNaming.nextLeagueRound(existingNames, month.year, month.month)?.let {
                    WarNameFormatter.displayName(WarNaming.format(month.year, month.month, it, type))
                }
            }
        }
    }
}
