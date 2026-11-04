package com.cocwar.next.domain.repository

import com.cocwar.next.domain.model.Member
import kotlinx.coroutines.flow.Flow

/**
 * 成员身份数据入口（Domain 层接口，实现在 data 层）。
 *
 * 身份一律按 [Member.id] / [Member.key] 操作；名字只用于创建与展示，
 * 不得用名字作为跨场关联依据（PRD 4.6）。
 */
interface MemberRepository {

    fun observeMembers(): Flow<List<Member>>

    fun observeMemberCount(): Flow<Int>

    suspend fun getById(memberId: Long): Member?

    suspend fun getByKey(key: String): Member?

    /** 精确按 canonicalName 查询（同名消歧与导入匹配用；不区分后缀）。 */
    suspend fun findByCanonicalName(canonicalName: String): Member?

    /** 插入新身份，返回带自增 id 的对象；`Member.id` 必须为 0。 */
    suspend fun insertMember(member: Member): Member

    /**
     * 删除身份。若仍被参战记录引用，数据库外键会拒绝（RESTRICT），
     * 此处抛 [MemberInUseException]（PRD 4.2.6 / 4.8）。
     */
    suspend fun deleteMember(memberId: Long)
}

/** 身份仍被历史战报引用，不能删除。 */
class MemberInUseException(val memberId: Long) :
    IllegalStateException("成员身份 $memberId 仍被战报引用，不能删除；请先合并或清空历史")
