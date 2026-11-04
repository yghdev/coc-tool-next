package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.repository.MemberInUseException
import com.cocwar.next.domain.repository.MemberRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 成员身份仓储实现（PRD 4.2.2 / 4.8）。
 *
 * 身份是永久概念：改名/合并只改它，不删；删除身份会被历史战报的外键 RESTRICT 阻止，
 * 本实现把数据库拒绝翻译成领域异常 [MemberInUseException]（PRD 4.2.6 / 4.8）。
 */
@Singleton
class MemberRepositoryImpl @Inject constructor(
    private val memberDao: MemberDao,
) : MemberRepository {

    override fun observeMembers(): Flow<List<Member>> =
        memberDao.observeAll().map { entities -> entities.map(MemberMapper::toDomain) }

    override fun observeMemberCount(): Flow<Int> = memberDao.observeCount()

    override suspend fun getById(memberId: Long): Member? =
        memberDao.getById(memberId)?.let(MemberMapper::toDomain)

    override suspend fun getByKey(key: String): Member? =
        memberDao.getByKey(key)?.let(MemberMapper::toDomain)

    override suspend fun findByCanonicalName(canonicalName: String): Member? =
        memberDao.findByCanonicalName(canonicalName)?.let(MemberMapper::toDomain)

    override suspend fun insertMember(member: Member): Member {
        require(member.id == Member.NO_ID) {
            "insertMember 只接受尚未落库的 Member（id = 0），收到 id = ${member.id}"
        }
        memberDao.getByKey(member.key)?.let { existing ->
            throw IllegalStateException("Member.key 已存在：${member.key}（已有身份 id=${existing.id}）")
        }
        memberDao.findByCanonicalName(member.canonicalName)?.let { existing ->
            throw IllegalStateException(
                "Member.canonicalName 已被占用：${member.canonicalName}（已有身份 id=${existing.id}）",
            )
        }
        val newId = try {
            memberDao.insert(MemberMapper.toEntity(member))
        } catch (exception: SQLiteConstraintException) {
            // 唯一索引兜底：并发写入或预检查漏网时仍给出清晰错误，不把 SQL 异常泄露到上层。
            throw IllegalStateException(
                "Member.key 或 canonicalName 与其他身份冲突：${member.key} / ${member.canonicalName}",
                exception,
            )
        }
        return member.copy(id = newId)
    }

    override suspend fun deleteMember(memberId: Long) {
        try {
            memberDao.deleteById(memberId)
        } catch (exception: SQLiteConstraintException) {
            // 外键 RESTRICT（PRD 4.2.6）拒绝删除仍有历史的身份。
            throw MemberInUseException(memberId)
        }
    }
}
