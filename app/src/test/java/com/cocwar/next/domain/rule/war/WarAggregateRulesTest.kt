package com.cocwar.next.domain.rule.war

import com.cocwar.next.domain.model.Attack
import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarEvent
import com.cocwar.next.domain.model.WarMember
import com.cocwar.next.domain.model.WarMemberWithAttacks
import com.cocwar.next.domain.model.WarType
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 战报聚合规则（PRD 6.1 / 6.9 / FR-1.6 / 6.12 附加断言）。
 *
 * 期望值全部来自 PRD 公式手算：Σ 有效贡献、理论最大星、已使用进攻均值、格式化、
 * Locale 无关、重算汇总与保存前校验。
 */
class WarAggregateRulesTest {

    private companion object {
        const val FIXED_TIME: Long = 1_700_000_000_000L
    }

    private fun createEvent(
        id: String = "evt-1",
        name: String = "0261101",
        type: WarType = WarType.WAR,
        round: Int = 0,
    ): WarEvent = WarEvent(
        id = id,
        externalKey = "key-$id",
        name = name,
        type = type,
        round = round,
        clanTotalStars = 0,
        clanTotalDestruction = "0%",
        isSample = false,
        createdAt = FIXED_TIME,
        importedAt = FIXED_TIME,
    )

    private fun createMember(
        id: Long = 1L,
        eventId: String = "evt-1",
        memberId: Long = 1L,
        playerName: String = "成员$memberId",
        rank: Int = 1,
        totalStars: Int = 0,
        role: Role = Role.MEMBER,
    ): WarMember = WarMember(
        id = id,
        eventId = eventId,
        memberId = memberId,
        rawName = playerName,
        playerName = playerName,
        rank = rank,
        roleSnapshot = role,
        totalStars = totalStars,
    )

    private fun createAttack(
        warMemberId: Long = 1L,
        order: Int = 1,
        destruction: Int = 100,
    ): Attack = Attack(
        warMemberId = warMemberId,
        order = order,
        destruction = destruction,
    )

    // ---------- Σ 有效贡献星数 ----------

    @Test
    fun `成员星数合计是有效贡献之和`() {
        val members = listOf(
            createMember(memberId = 1, rank = 1, totalStars = 3),
            createMember(memberId = 2, rank = 2, totalStars = 2),
            createMember(memberId = 3, rank = 3, totalStars = 0),
        )

        assertEquals(5, WarAggregateRules.sumValidContributions(members))
        assertEquals(0, WarAggregateRules.sumValidContributions(emptyList()))
    }

    /**
     * PRD 6.9 要求「-1 按 0 计」，但冻结的 [WarMember] 契约（PRD 4.2.3）已禁止负星数，
     * 因此 -1 在模型层就被拒绝、不会流入求和；统计层的 max(0, …) 只是防御。
     */
    @Test
    fun `模型层拒绝负星数因此不会流入求和`() {
        assertThrows(IllegalArgumentException::class.java) {
            createMember(totalStars = -1)
        }
    }

    @Test
    fun `理论最大星为参战人数乘三`() {
        assertEquals(0, WarAggregateRules.theoreticalMaxStars(0))
        assertEquals(3, WarAggregateRules.theoreticalMaxStars(1))
        assertEquals(120, WarAggregateRules.theoreticalMaxStars(40))
        assertThrows(IllegalArgumentException::class.java) {
            WarAggregateRules.theoreticalMaxStars(-1)
        }
    }

    // ---------- 已使用进攻均值与格式化（PRD 6.9） ----------

    @Test
    fun `场均摧毁率忽略空刀占位`() {
        // 100 + 75 的均值 = 175 / 2 = 87.5；destruction=0 的空刀不进分母。
        val attacks = listOf(
            createAttack(order = 1, destruction = 100),
            createAttack(order = 2, destruction = 75),
            createAttack(order = 1, destruction = 0),
        )

        assertEquals(87.5, WarAggregateRules.averageDestruction(attacks)!!, 1e-9)
        assertEquals("87.5%", WarAggregateRules.formatClanTotalDestruction(attacks))
    }

    @Test
    fun `无已使用进攻时均值为null并格式化为零百分比`() {
        assertNull(WarAggregateRules.averageDestruction(emptyList()))
        assertNull(WarAggregateRules.averageDestruction(listOf(createAttack(destruction = 0))))

        assertEquals("0%", WarAggregateRules.formatClanTotalDestruction(emptyList()))
        assertEquals("0%", WarAggregateRules.formatClanTotalDestruction(listOf(createAttack(destruction = 0))))
    }

    @Test
    fun `摧毁率格式化保留一位小数`() {
        assertEquals(
            "100.0%",
            WarAggregateRules.formatClanTotalDestruction(listOf(createAttack(destruction = 100))),
        )
        assertEquals(
            "75.0%",
            WarAggregateRules.formatClanTotalDestruction(
                listOf(
                    createAttack(order = 1, destruction = 100),
                    createAttack(order = 2, destruction = 0),
                    createAttack(order = 1, destruction = 50),
                ),
            ),
        )
    }

    @Test
    fun `摧毁率格式化与设备Locale无关`() {
        val attacks = listOf(
            createAttack(order = 1, destruction = 100),
            createAttack(order = 2, destruction = 75),
        )
        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            // 德语环境默认十进制逗号；契约要求 "87.5%"，不能出现 "87,5%"。
            assertEquals("87.5%", WarAggregateRules.formatClanTotalDestruction(attacks))

            Locale.setDefault(Locale.FRANCE)
            assertEquals("87.5%", WarAggregateRules.formatClanTotalDestruction(attacks))
        } finally {
            Locale.setDefault(originalLocale)
        }
        assertEquals(originalLocale, Locale.getDefault())
    }

    // ---------- 重算汇总（PRD 6.9） ----------

    @Test
    fun `recomputeSummary 重算星数与摧毁率且其他字段不变`() {
        val event = createEvent()
        val members = listOf(
            WarMemberWithAttacks(
                warMember = createMember(id = 1, memberId = 1, rank = 1, totalStars = 3),
                attacks = listOf(createAttack(warMemberId = 1, order = 1, destruction = 100)),
            ),
            WarMemberWithAttacks(
                warMember = createMember(id = 2, memberId = 2, rank = 2, totalStars = 2),
                attacks = listOf(
                    createAttack(warMemberId = 2, order = 1, destruction = 50),
                    createAttack(warMemberId = 2, order = 2, destruction = 0),
                ),
            ),
        )

        val recomputed = WarAggregateRules.recomputeSummary(event, members)

        assertEquals(5, recomputed.clanTotalStars)
        assertEquals("75.0%", recomputed.clanTotalDestruction)
        assertEquals(event.id, recomputed.id)
        assertEquals(event.externalKey, recomputed.externalKey)
        assertEquals(event.name, recomputed.name)
        assertEquals(event.type, recomputed.type)
        assertEquals(event.round, recomputed.round)
        assertEquals(event.createdAt, recomputed.createdAt)
        assertEquals(event.importedAt, recomputed.importedAt)
    }

    @Test
    fun `recomputeSummary 无成员时归零`() {
        val recomputed = WarAggregateRules.recomputeSummary(
            createEvent().copy(clanTotalStars = 9, clanTotalDestruction = "99%"),
            emptyList(),
        )

        assertEquals(0, recomputed.clanTotalStars)
        assertEquals("0%", recomputed.clanTotalDestruction)
    }

    // ---------- 保存前校验（PRD FR-1.6） ----------

    @Test
    fun `合法战报校验无违规`() {
        val members = listOf(
            WarMemberWithAttacks(
                warMember = createMember(id = 1, memberId = 1, playerName = "张三", rank = 1, totalStars = 3),
                attacks = listOf(createAttack(warMemberId = 1, order = 1, destruction = 100)),
            ),
            WarMemberWithAttacks(
                warMember = createMember(id = 2, memberId = 2, playerName = "李四", rank = 2, totalStars = 2),
                attacks = listOf(
                    createAttack(warMemberId = 2, order = 1, destruction = 100),
                    createAttack(warMemberId = 2, order = 2, destruction = 0),
                ),
            ),
        )

        assertEquals(emptyList<WarAggregateRules.Violation>(), WarAggregateRules.validate(createEvent(), members))
    }

    @Test
    fun `重复rank是错误`() {
        val members = listOf(
            WarMemberWithAttacks(createMember(id = 1, memberId = 1, playerName = "张三", rank = 1)),
            WarMemberWithAttacks(createMember(id = 2, memberId = 2, playerName = "李四", rank = 1)),
        )

        assertTrue(WarAggregateRules.validate(createEvent(), members).any { it.isError })
    }

    @Test
    fun `同场展示名允许重复`() {
        val members = listOf(
            WarMemberWithAttacks(createMember(id = 1, memberId = 1, playerName = "余味", rank = 1)),
            WarMemberWithAttacks(createMember(id = 2, memberId = 2, playerName = "余味", rank = 2)),
        )

        assertTrue(WarAggregateRules.validate(createEvent(), members).none { it.isError })
    }

    @Test
    fun `同一成员身份同场出现两次是错误`() {
        val members = listOf(
            WarMemberWithAttacks(createMember(id = 1, memberId = 1, playerName = "张三", rank = 1)),
            WarMemberWithAttacks(createMember(id = 2, memberId = 1, playerName = "张三二号", rank = 2)),
        )

        assertTrue(WarAggregateRules.validate(createEvent(), members).any { it.isError })
    }

    @Test
    fun `联赛两个进攻槽位是错误`() {
        val leagueEvent = createEvent(type = WarType.LEAGUE, round = 1)
        val members = listOf(
            WarMemberWithAttacks(
                warMember = createMember(id = 1, memberId = 1, playerName = "张三", rank = 1),
                attacks = listOf(
                    createAttack(warMemberId = 1, order = 1, destruction = 100),
                    createAttack(warMemberId = 1, order = 2, destruction = 50),
                ),
            ),
        )

        assertTrue(WarAggregateRules.validate(leagueEvent, members).any { it.isError })
    }

    @Test
    fun `星数超过理论最大只告警不阻断`() {
        // 1 人 × 3 = 理论最大 3 星；成员星数 4 ⇒ 只 warning，不允许是 error（PRD 6.8 / 6.12）。
        val members = listOf(
            WarMemberWithAttacks(
                warMember = createMember(id = 1, memberId = 1, playerName = "张三", rank = 1, totalStars = 4),
            ),
        )

        val violations = WarAggregateRules.validate(createEvent(), members)

        assertEquals(1, violations.size)
        assertFalse(violations.single().isError)
        assertTrue(violations.single().message.contains("理论最大星"))
    }

    @Test
    fun `联赛每月最多七场`() {
        assertTrue(WarAggregateRules.canAppendLeagueRound(0))
        assertTrue(WarAggregateRules.canAppendLeagueRound(6))
        assertFalse(WarAggregateRules.canAppendLeagueRound(7))
        assertThrows(IllegalArgumentException::class.java) {
            WarAggregateRules.canAppendLeagueRound(-1)
        }
    }
}
