package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.RosterEntry

/**
 * 成员详情读模型（PRD FR-6.5，P1）。
 *
 * 「入册时间」优先取 [RosterEntry.joinedAt]；未知时由 UI 改用 [firstWarCreatedAt]
 * 并明确标注为「首次参战」推导值；两者都没有显示「暂无记录」。
 */
data class MemberDetailData(
    val member: Member,
    val rosterEntry: RosterEntry?,
    val warRecordCount: Int,
    val firstWarCreatedAt: Long?,
    val pendingWarRecordCount: Int,
)

/** 成员详情只读查询（FR-6.5）；与写路径分离，避免 ViewModel 触碰 DAO。 */
interface MemberDetailRepository {

    /** 成员不存在返回 null。 */
    suspend fun getDetail(memberId: Long): MemberDetailData?
}
