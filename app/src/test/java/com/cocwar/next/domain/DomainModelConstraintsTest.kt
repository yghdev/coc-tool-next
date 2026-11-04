package com.cocwar.next.domain

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Member
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.RosterEntry
import com.cocwar.next.domain.model.RosterMember
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarEventDetail
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 冻结领域模型的构造约束（PRD 4.2 / 6.8）。
 *
 * 这些约束是数据库 CHECK 之前的最后一道闸门：非法值必须在模型层直接抛
 * [IllegalArgumentException]，不能以「看起来能显示」的错误数据流入统计。
 */
class DomainModelConstraintsTest {

    private companion object {
        const val FIXED_TIME: Long = 1_700_000_000_000L
    }

    private fun createEvent(
        id: String = "evt-1",
        externalKey: String = "key-1",
        name: String = "0261101",
        type: WarType = WarType.WAR,
        round: Int = 0,
        clanTotalStars: Int = 0,
    ): WarEvent = WarEvent(
        id = id,
        externalKey = externalKey,
        name = name,
        type = type,
        round = round,
        clanTotalStars = clanTotalStars,
        clanTotalDestruction = "0%",
        createdAt = FIXED_TIME,
        importedAt = FIXED_TIME,
    )

    private fun createWarMember(
        id: Long = 1L,
        eventId: String = "evt-1",
        memberId: Long = 1L,
        rawName: String = "张三",
        playerName: String = "张三",
        rank: Int = 1,
        totalStars: Int = 0,
    ): WarMember = WarMember(
        id = id,
        eventId = eventId,
        memberId = memberId,
        rawName = rawName,
        playerName = playerName,
        rank = rank,
        roleSnapshot = Role.MEMBER,
        totalStars = totalStars,
    )

    private fun createAttack(
        id: Long = 0L,
        warMemberId: Long = 1L,
        order: Int = 1,
        destruction: Int = 100,
        opponentRank: Int? = null,
        rawStars: Int? = null,
    ): Attack = Attack(
        id = id,
        warMemberId = warMemberId,
        order = order,
        destruction = destruction,
        opponentRank = opponentRank,
        rawStars = rawStars,
    )

    // ---------- WarEvent（PRD 4.2.1） ----------

    @Test
    fun `WarEvent 类型与场次必须联动`() {
        assertEquals(WarType.WAR, createEvent(type = WarType.WAR, round = 0).type)
        assertEquals(WarType.LEAGUE, createEvent(type = WarType.LEAGUE, round = 7).type)

        assertThrows(IllegalArgumentException::class.java) {
            createEvent(type = WarType.WAR, round = 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            createEvent(type = WarType.LEAGUE, round = 0)
        }
        assertThrows(IllegalArgumentException::class.java) {
            createEvent(type = WarType.LEAGUE, round = 8)
        }
    }

    @Test
    fun `WarEvent 非空与非负约束`() {
        assertThrows(IllegalArgumentException::class.java) { createEvent(id = " ") }
        assertThrows(IllegalArgumentException::class.java) { createEvent(externalKey = " ") }
        assertThrows(IllegalArgumentException::class.java) { createEvent(name = " ") }
        assertThrows(IllegalArgumentException::class.java) { createEvent(clanTotalStars = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            WarEvent("e", "k", "0261101", WarType.WAR, 0, 0, "0%", false, createdAt = 0L, importedAt = FIXED_TIME)
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarEvent("e", "k", "0261101", WarType.WAR, 0, 0, "0%", false, createdAt = FIXED_TIME, importedAt = 0L)
        }
    }

    // ---------- Attack（PRD 4.2.4） ----------

    @Test
    fun `Attack 摧毁率必须在0到100之间`() {
        assertEquals(0, createAttack(destruction = 0).destruction)
        assertEquals(100, createAttack(destruction = 100).destruction)

        assertThrows(IllegalArgumentException::class.java) { createAttack(destruction = 101) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(destruction = -1) }
    }

    @Test
    fun `Attack 原始星数必须为0到3或null`() {
        assertEquals(3, createAttack(rawStars = 3).rawStars)
        assertEquals(null, createAttack(rawStars = null).rawStars)

        assertThrows(IllegalArgumentException::class.java) { createAttack(rawStars = 4) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(rawStars = -1) }
    }

    @Test
    fun `Attack 对手排名必须为1到50或null`() {
        assertEquals(50, createAttack(opponentRank = 50).opponentRank)

        assertThrows(IllegalArgumentException::class.java) { createAttack(opponentRank = 0) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(opponentRank = 51) }
    }

    @Test
    fun `Attack 进攻序号与外键约束`() {
        assertThrows(IllegalArgumentException::class.java) { createAttack(order = 0) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(order = 3) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(warMemberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { createAttack(id = -1L) }
    }

    // ---------- WarMember（PRD 4.2.3） ----------

    @Test
    fun `WarMember 排名与成员身份约束`() {
        assertThrows(IllegalArgumentException::class.java) { createWarMember(rank = 0) }
        assertThrows(IllegalArgumentException::class.java) { createWarMember(memberId = 0L) }
        assertThrows(IllegalArgumentException::class.java) { createWarMember(eventId = " ") }
        assertThrows(IllegalArgumentException::class.java) { createWarMember(id = -1L) }
    }

    @Test
    fun `WarMember 名字非空与星数非负`() {
        assertThrows(IllegalArgumentException::class.java) { createWarMember(rawName = " ") }
        assertThrows(IllegalArgumentException::class.java) { createWarMember(playerName = " ") }
        assertThrows(IllegalArgumentException::class.java) { createWarMember(totalStars = -1) }
    }

    // ---------- Member（PRD 4.2.2） ----------

    @Test
    fun `Member 稳定身份键与显示名非空`() {
        val member = Member(id = 1L, key = "uuid-1", canonicalName = "余味", createdAt = FIXED_TIME)
        assertEquals("uuid-1", member.key)

        assertThrows(IllegalArgumentException::class.java) {
            Member(key = " ", canonicalName = "余味", createdAt = FIXED_TIME)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Member(key = "uuid-1", canonicalName = " ", createdAt = FIXED_TIME)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Member(key = "uuid-1", canonicalName = "余味", createdAt = 0L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            Member(id = -1L, key = "uuid-1", canonicalName = "余味", createdAt = FIXED_TIME)
        }
    }

    // ---------- RosterEntry / RosterMember（PRD 4.2.5） ----------

    @Test
    fun `RosterEntry 排序号非负与成员外键`() {
        val entry = RosterEntry(memberId = 1L, role = Role.LEADER, joinedAt = FIXED_TIME, sortOrder = 1024)
        assertEquals(1024, entry.sortOrder)

        assertThrows(IllegalArgumentException::class.java) {
            RosterEntry(memberId = 1L, role = Role.LEADER, sortOrder = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RosterEntry(memberId = 0L, role = Role.LEADER, sortOrder = 1024)
        }
        assertThrows(IllegalArgumentException::class.java) {
            RosterEntry(memberId = 1L, role = Role.LEADER, joinedAt = 0L, sortOrder = 1024)
        }
    }

    @Test
    fun `RosterMember 成员身份与在册记录必须一致`() {
        val member = Member(id = 1L, key = "uuid-1", canonicalName = "余味", createdAt = FIXED_TIME)
        val entry = RosterEntry(memberId = 1L, role = Role.MEMBER, sortOrder = 1024)
        assertEquals(member.id, RosterMember(member, entry).member.id)

        assertThrows(IllegalArgumentException::class.java) {
            RosterMember(member, entry.copy(memberId = 2L))
        }
    }

    // ---------- 读模型（PRD 4.2.3 / 4.2.4） ----------

    @Test
    fun `WarMemberWithAttacks 进攻order必须唯一且最多两个槽位`() {
        val warMember = createWarMember()
        val valid = WarMemberWithAttacks(
            warMember = warMember,
            attacks = listOf(createAttack(order = 1), createAttack(order = 2)),
        )
        assertEquals(2, valid.attacks.size)

        assertThrows(IllegalArgumentException::class.java) {
            WarMemberWithAttacks(
                warMember = warMember,
                attacks = listOf(createAttack(order = 1), createAttack(order = 1)),
            )
        }
        assertThrows(IllegalArgumentException::class.java) {
            WarMemberWithAttacks(
                warMember = warMember,
                attacks = listOf(
                    createAttack(order = 1, destruction = 10),
                    createAttack(order = 2, destruction = 20),
                    createAttack(order = 1, destruction = 30),
                ),
            )
        }
    }

    @Test
    fun `WarEventDetail 成员必须属于该场次`() {
        val event = createEvent()
        val memberOfEvent = createWarMember(eventId = event.id)
        val detail = WarEventDetail(
            event = event,
            members = listOf(WarMemberWithAttacks(memberOfEvent, emptyList())),
        )
        assertEquals(event.id, detail.event.id)

        assertThrows(IllegalArgumentException::class.java) {
            WarEventDetail(
                event = event,
                members = listOf(
                    WarMemberWithAttacks(createWarMember(eventId = "evt-2"), emptyList()),
                ),
            )
        }
    }
}
