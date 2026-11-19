package com.cocwar.next.data

import com.cocwar.next.domain.imports.ImportAttackInput
import com.cocwar.next.domain.imports.ImportCommitRequest
import com.cocwar.next.domain.imports.ImportCommitRow
import com.cocwar.next.domain.imports.ImportIdentityChoice
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType

/**
 * 导入契约测试数据构造器（PRD FR-1.3 / FR-1.6 / 4.6.3）。
 *
 * 只构造**符合契约的真实形态**：默认 1 个进攻槽位（联赛形态），
 * 部落战由调用方显式传 2 个槽位；`-1` 一律不出现（保存前应已归零，PRD FR-1.4）。
 */
internal object ImportTestData {

    fun attack(
        order: Int = 1,
        destruction: Int = 0,
        opponentRank: Int? = null,
        rawStars: Int? = null,
    ): ImportAttackInput = ImportAttackInput(
        order = order,
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    /**
     * 一行成员的最终提交数据。
     *
     * 默认 `identity = New(playerName)`：新成员导入后同时写入在册记录（FR-1.5 / FR-1.6）。
     */
    fun row(
        rank: Int,
        rawName: String = "成员$rank",
        playerName: String = rawName,
        role: Role = Role.MEMBER,
        totalStars: Int = 0,
        linkStatus: LinkStatus = LinkStatus.CONFIRMED,
        identity: ImportIdentityChoice = ImportIdentityChoice.New(playerName),
        attacks: List<ImportAttackInput> = listOf(attack(order = 1)),
    ): ImportCommitRow = ImportCommitRow(
        rank = rank,
        rawName = rawName,
        playerName = playerName,
        roleSnapshot = role,
        totalStars = totalStars,
        linkStatus = linkStatus,
        identity = identity,
        attacks = attacks,
    )

    fun request(
        rows: List<ImportCommitRow>,
        type: WarType = WarType.WAR,
        createdAt: Long = TestData.MARCH_2026_START,
        name: String? = null,
        sourceBatchId: String? = null,
    ): ImportCommitRequest = ImportCommitRequest(
        type = type,
        createdAt = createdAt,
        name = name,
        rows = rows,
        sourceBatchId = sourceBatchId,
    )
}
