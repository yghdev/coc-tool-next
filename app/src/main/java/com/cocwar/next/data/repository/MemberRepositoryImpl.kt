package com.cocwar.next.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.cocwar.next.data.local.dao.MemberDao
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.domain.imports.MemberCandidateProfile
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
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

    /**
     * 身份候选（PRD FR-1.5 / 4.6.3）：全部身份 + 在册状态。
     *
     * 排序由 DAO 的 SQL 保证（在册优先 → sortOrder 升序 → id 升序），调用方不再猜；
     * 在册职位的 wire 值解析失败直接抛错（failure-fast），不静默降级成默认职位——
     * 静默降级会让预览页把「长老」显示成「成员」，属于会污染统计的假数据。
     */
    override suspend fun getIdentityCandidates(): List<MemberCandidateProfile> =
        memberDao.getIdentityCandidates().map { row ->
            MemberCandidateProfile(
                memberId = row.member.id,
                canonicalName = row.member.canonicalName,
                inRoster = row.rosterSortOrder != null,
                sortOrder = row.rosterSortOrder,
                role = row.rosterRole?.let { wire ->
                    requireNotNull(Role.fromWire(wire)) {
                        "roster_entries.role 出现非法取值：$wire（PRD 4.2.5）"
                    }
                },
            )
        }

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
