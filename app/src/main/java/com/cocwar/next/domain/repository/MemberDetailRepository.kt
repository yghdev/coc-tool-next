package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.MemberMonthlyStats
import kotlinx.coroutines.flow.Flow

/**
 * 成员详情读模型（PRD FR-6.5，P1）。
 *
 * 「入册时间」优先取 [RosterEntry.joinedAt]；未知时由 UI 改用 [MemberDetailData.firstWarCreatedAt]
 * 并明确标注为「首次参战」推导值；两者都没有显示「暂无记录」。
 */
data class MemberDetailData(
    val member: Member,
    val rosterEntry: RosterEntry?,
    val warRecordCount: Int,
    val firstWarCreatedAt: Long?,
    val pendingWarRecordCount: Int,
)

/** 成员单类型月度统计（成员详情页的轻量读，PRD FR-6.5）。 */
data class MemberMonthData(
    val stats: MemberMonthlyStats,
    /** 该类型当月总场次（与统计页总览口径一致，是成员参与率的分母）。 */
    val totalEventCount: Int,
)

/** 成员详情只读查询（FR-6.5）；与写路径分离，避免 ViewModel 触碰 DAO。 */
interface MemberDetailRepository {

    /** 成员不存在返回 null。 */
    suspend fun getDetail(memberId: Long): MemberDetailData?

    /**
     * 单成员的月度统计（轻量读：只取该成员参战的场次，不订阅全月统计管线）。
     *
     * 行存在口径与统计页的成员视图一致：
     * - 花名册非空：在册成员必有一行（零参战为补零行），离队成员返回 null；
     * - 花名册为空：退回「按战绩列出」口径，该成员当月无战绩时返回 null。
     */
    fun observeMemberMonth(
        memberId: Long,
        type: WarType,
        year: Int,
        month: Int,
    ): Flow<MemberMonthData?>
}
