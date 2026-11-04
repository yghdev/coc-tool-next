package com.cocwar.next.data

import com.cocwar.next.data.local.dao.RosterEntryWithMember
import com.cocwar.next.data.mapper.AttackMapper
import com.cocwar.next.data.mapper.MemberMapper
import com.cocwar.next.data.mapper.RosterMapper
import com.cocwar.next.data.mapper.WarEventMapper
import com.cocwar.next.data.mapper.WarMemberMapper
import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Entity ↔ Domain 映射测试（PRD 4.2 / 7.2）。
 *
 * 锁住三个易错点：枚举必须按 **wire value** 存取、`id = 0` 的「未落库」语义、
 * 数据库里出现非法枚举值时映射直接失败而不是猜一个默认值。
 */
class MapperTest {

    @Test
    fun `WarEvent 双向映射且 type 按 wire value`() {
        val entity = TestEntities.warEvent(
            id = "evt-1",
            name = "1260303",
            type = "league",
            round = 3,
            clanTotalStars = 17,
            clanTotalDestruction = "87.5%",
            isSample = true,
        )

        val domain = WarEventMapper.toDomain(entity)

        assertEquals("evt-1", domain.id)
        assertEquals("evt-1", domain.externalKey)
        assertEquals("1260303", domain.name)
        assertEquals(WarType.LEAGUE, domain.type)
        assertEquals(3, domain.round)
        assertEquals(17, domain.clanTotalStars)
        assertEquals("87.5%", domain.clanTotalDestruction)
        assertEquals(true, domain.isSample)
        assertEquals(TestData.MARCH_2026_START, domain.createdAt)
        assertEquals(entity, WarEventMapper.toEntity(domain))
    }

    @Test
    fun `WarEvent 非法 type 映射失败`() {
        val corrupted = TestEntities.warEvent(type = "WAR")
        assertThrows(IllegalArgumentException::class.java) {
            WarEventMapper.toDomain(corrupted)
        }
    }

    @Test
    fun `Member 映射保留未落库 id 与非零 id`() {
        val draft = TestData.member(canonicalName = "余味", key = "uuid-余味")

        val draftEntity = MemberMapper.toEntity(draft)

        assertEquals(0L, draftEntity.id)
        assertEquals("uuid-余味", draftEntity.key)
        assertEquals("余味", draftEntity.canonicalName)
        assertEquals(draft, MemberMapper.toDomain(draftEntity))

        val persisted = draft.copy(id = 42L)
        assertEquals(42L, MemberMapper.toEntity(persisted).id)
        assertEquals(persisted, MemberMapper.toDomain(MemberMapper.toEntity(persisted)))
    }

    @Test
    fun `WarMember 双向映射且 role linkStatus 按 wire value`() {
        val entity = TestEntities.warMember(
            eventId = "evt-1",
            memberId = 7L,
            rank = 3,
            rawName = "余味",
            playerName = "余味2",
            roleSnapshot = "coLeader",
            totalStars = 4,
            linkStatus = "pending",
        ).copy(id = 11L)

        val domain = WarMemberMapper.toDomain(entity)

        assertEquals(11L, domain.id)
        assertEquals("evt-1", domain.eventId)
        assertEquals(7L, domain.memberId)
        assertEquals("余味", domain.rawName)
        assertEquals("余味2", domain.playerName)
        assertEquals(3, domain.rank)
        assertEquals(Role.CO_LEADER, domain.roleSnapshot)
        assertEquals(4, domain.totalStars)
        assertEquals(LinkStatus.PENDING, domain.linkStatus)
        assertEquals(entity, WarMemberMapper.toEntity(domain))
    }

    @Test
    fun `WarMember 非法枚举映射失败`() {
        assertThrows(IllegalArgumentException::class.java) {
            WarMemberMapper.toDomain(
                TestEntities.warMember("evt-1", 7L, roleSnapshot = "viceLeader"),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarMemberMapper.toDomain(
                TestEntities.warMember("evt-1", 7L, linkStatus = "confirmed2"),
            )
        }
    }

    @Test
    fun `Attack 映射 order 与可空字段`() {
        val entity = TestEntities.attack(
            warMemberId = 9L,
            attackOrder = 2,
            destruction = 0,
            opponentRank = null,
            rawStars = 3,
        ).copy(id = 5L)

        val domain = AttackMapper.toDomain(entity)

        assertEquals(5L, domain.id)
        assertEquals(9L, domain.warMemberId)
        assertEquals("Domain 字段叫 order，数据库列叫 attack_order", 2, domain.order)
        assertEquals(0, domain.destruction)
        assertNull(domain.opponentRank)
        assertEquals(3, domain.rawStars)
        assertEquals(entity, AttackMapper.toEntity(domain))
    }

    @Test
    fun `RosterEntry 双向映射且 role 按 wire value`() {
        val entity = TestEntities.rosterEntry(
            memberId = 11L,
            role = "leader",
            joinedAt = null,
            sortOrder = 2048,
        )

        val domain = RosterMapper.toDomain(entity)

        assertEquals(11L, domain.memberId)
        assertEquals(Role.LEADER, domain.role)
        assertNull(domain.joinedAt)
        assertEquals(2048, domain.sortOrder)
        assertEquals(entity, RosterMapper.toEntity(domain))
        assertThrows(IllegalArgumentException::class.java) {
            RosterMapper.toDomain(entity.copy(role = "owner"))
        }
    }

    @Test
    fun `花名册联表行映射为 RosterMember`() {
        val row = RosterEntryWithMember(
            entry = TestEntities.rosterEntry(memberId = 11L, role = "elder", sortOrder = 1024),
            member = TestEntities.member(canonicalName = "余味", key = "uuid-余味").copy(id = 11L),
        )

        val rosterMember = RosterMapper.toDomain(row)

        assertEquals(11L, rosterMember.member.id)
        assertEquals("余味", rosterMember.member.canonicalName)
        assertEquals("uuid-余味", rosterMember.member.key)
        assertEquals(11L, rosterMember.entry.memberId)
        assertEquals(Role.ELDER, rosterMember.entry.role)
        assertEquals(1024, rosterMember.entry.sortOrder)
    }
}
