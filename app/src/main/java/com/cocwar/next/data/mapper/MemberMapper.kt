package com.cocwar.next.data.mapper

import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.domain.model.Member

/**
 * [MemberEntity] ↔ [Member] 映射（PRD 4.2.2）。
 *
 * `id = 0` 表示「尚未落库」：写入前为 0，`@Insert` 后由 SQLite 自增分配新 id。
 * 映射本身无副作用，不负责分配 id。
 */
object MemberMapper {

    fun toDomain(entity: MemberEntity): Member = Member(
        id = entity.id,
        key = entity.key,
        canonicalName = entity.canonicalName,
        createdAt = entity.createdAt,
    )

    fun toEntity(member: Member): MemberEntity = MemberEntity(
        id = member.id,
        key = member.key,
        canonicalName = member.canonicalName,
        createdAt = member.createdAt,
    )
}
