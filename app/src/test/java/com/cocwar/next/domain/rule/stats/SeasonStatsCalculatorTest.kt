package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.WarType
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 联赛赛季视图（PRD FR-5 / 6.6）。
 *
 * fixture 手算：常规联赛单场 25 人 / 20 出刀 / 40 星 / 理论最大 75 / 场均 70.0；
 * 11 月第 7 场为满场：25 人 / 25 出刀 / 75 星 / 理论最大 75。
 * 10 月第 3 场少 1 人（40 号缺阵），所以 10 月理论最大 = 75 + 72 + 75 = 222。
 */
class SeasonStatsCalculatorTest {

    private val eps = 1e-9

    private fun fixtureSeason(month: Int) = SeasonStatsCalculator.calculate(
        year = 2026,
        month = month,
        details = StatsFixture20.leagueDetails(month),
        members = StatsFixture20.members,
        roster = StatsFixture20.roster,
    )

    private fun paddedName(memberId: Int): String = "成员" + memberId.toString().padStart(2, '0')

    // ---------- Hero（FR-5.2） ----------

    @Test
    fun `fixture 九月hero与手算一致`() {
        val season = fixtureSeason(9)

        assertEquals(2026, season.year)
        assertEquals(9, season.month)
        assertEquals(2, season.hero.recordedRounds)
        assertEquals(80, season.hero.totalStars)
        assertEquals(150, season.hero.maxStarsSum)
        assertEquals(8.0 / 15.0, season.hero.starCompletion, eps)
        assertEquals(0, season.hero.fullRoundCount)
        assertEquals(0.0, season.hero.fullRoundRate, eps)
    }

    @Test
    fun `fixture 十月hero分母按每场人数计算`() {
        val season = fixtureSeason(10)

        assertEquals(3, season.hero.recordedRounds)
        assertEquals(120, season.hero.totalStars)
        // 10 月第 3 场少 1 人：75 + 72 + 75 = 222。
        assertEquals(222, season.hero.maxStarsSum)
        assertEquals(120.0 / 222.0, season.hero.starCompletion, eps)
        assertEquals(0, season.hero.fullRoundCount)
        assertEquals(0.0, season.hero.fullRoundRate, eps)
    }

    @Test
    fun `fixture 十一月hero含满场 满场率分母是已录场次`() {
        val season = fixtureSeason(11)

        assertEquals(3, season.hero.recordedRounds)
        assertEquals(155, season.hero.totalStars)
        assertEquals(225, season.hero.maxStarsSum)
        assertEquals(155.0 / 225.0, season.hero.starCompletion, eps)
        assertEquals(1, season.hero.fullRoundCount)
        assertEquals(1.0 / 3.0, season.hero.fullRoundRate, eps)
    }

    // ---------- 场次总览（FR-5.3） ----------

    @Test
    fun `fixture 九月场次按round升序且未满场`() {
        val season = fixtureSeason(9)

        assertEquals(listOf(1, 2), season.rounds.map { it.round })
        assertEquals(listOf("league-2026-09-01", "league-2026-09-02"), season.rounds.map { it.eventId })
        season.rounds.forEach { round ->
            assertEquals(25, round.memberCount)
            assertEquals(20, round.attackedMemberCount)
            assertEquals(40, round.totalStars)
            assertEquals(75, round.maxStars)
            assertFalse(round.isFull)
        }
    }

    @Test
    fun `fixture 十月缺场次只展示已录场次`() {
        val season = fixtureSeason(10)

        // 只录了第 1、3、6 场：不占位补 2/4/5/7。
        assertEquals(listOf(1, 3, 6), season.rounds.map { it.round })
        val third = season.rounds.first { it.round == 3 }
        assertEquals(24, third.memberCount)
        assertEquals(20, third.attackedMemberCount)
        assertEquals(40, third.totalStars)
        assertEquals(72, third.maxStars)
        assertFalse(third.isFull)
    }

    @Test
    fun `fixture 十一月第7场满场`() {
        val season = fixtureSeason(11)

        assertEquals(listOf(1, 2, 7), season.rounds.map { it.round })
        val full = season.rounds.first { it.round == 7 }
        assertEquals(25, full.memberCount)
        assertEquals(25, full.attackedMemberCount)
        assertEquals(75, full.totalStars)
        assertEquals(75, full.maxStars)
        assertTrue(full.isFull)
    }

    // ---------- 成员轮换（FR-5.4） ----------

    @Test
    fun `fixture 九月成员轮换字段与手算一致`() {
        val season = fixtureSeason(9)
        val byId = season.members.associateBy { it.memberId }

        assertEquals(25, season.members.size)

        val member1 = byId.getValue(1)
        assertEquals("成员01", member1.displayName)
        assertTrue(member1.inRoster)
        assertEquals(2, member1.appearedRounds)
        assertEquals(2, member1.attackedRounds)
        assertEquals(0, member1.absentRounds)
        assertEquals(6, member1.totalStars)
        assertEquals(2, member1.threeStarCount)

        val member11 = byId.getValue(11)
        assertEquals(2, member11.appearedRounds)
        assertEquals(2, member11.attackedRounds)
        assertEquals(0, member11.absentRounds)
        assertEquals(2, member11.totalStars)
        assertEquals(0, member11.threeStarCount)

        val member36 = byId.getValue(36)
        assertEquals("余味1", member36.displayName)
        assertFalse(member36.inRoster)
        assertEquals(2, member36.appearedRounds)
        assertEquals(0, member36.attackedRounds)
        assertEquals(0, member36.absentRounds)
        assertEquals(0, member36.totalStars)
        assertEquals(0, member36.threeStarCount)

        // 21..30 号只打部落战，不出现在联赛赛季里。
        assertTrue(season.members.none { it.memberId in 21L..30L })
    }

    @Test
    fun `fixture 十月成员40因缺场出现缺阵1场`() {
        val season = fixtureSeason(10)
        val byId = season.members.associateBy { it.memberId }

        val member40 = byId.getValue(40)
        assertEquals(2, member40.appearedRounds)
        assertEquals(0, member40.attackedRounds)
        assertEquals(1, member40.absentRounds)
        assertEquals(0, member40.totalStars)

        // 其余 36..39 号三场全勤，缺阵 0。
        (36L..39L).forEach { memberId ->
            assertEquals(0, byId.getValue(memberId).absentRounds)
            assertEquals(3, byId.getValue(memberId).appearedRounds)
        }
        assertEquals(3, season.hero.recordedRounds)
    }

    @Test
    fun `fixture 十一月轮换含满场出刀`() {
        val season = fixtureSeason(11)
        val byId = season.members.associateBy { it.memberId }

        val member36 = byId.getValue(36)
        assertEquals(3, member36.appearedRounds)
        assertEquals(1, member36.attackedRounds)
        assertEquals(0, member36.absentRounds)
        assertEquals(3, member36.totalStars)
        assertEquals(1, member36.threeStarCount)

        val member1 = byId.getValue(1)
        assertEquals(3, member1.appearedRounds)
        assertEquals(3, member1.attackedRounds)
        assertEquals(9, member1.totalStars)
        assertEquals(3, member1.threeStarCount)
    }

    @Test
    fun `fixture 成员排序为总星数降序再出刀场次降序再名字升序`() {
        val season = fixtureSeason(9)

        val expected = (1..10).map { paddedName(it) } +
            (11..20).map { paddedName(it) } +
            listOf("余味1", "余味2", "成员38", "成员39", "成员40")
        assertEquals(expected, season.members.map { it.displayName })
    }

    // ---------- 空态与边界 ----------

    @Test
    fun `空月份返回全零hero与空场次`() {
        val season = SeasonStatsCalculator.calculate(
            year = 2026,
            month = 12,
            details = emptyList(),
            members = StatsFixture20.members,
            roster = StatsFixture20.roster,
        )

        assertEquals(2026, season.year)
        assertEquals(12, season.month)
        assertEquals(0, season.hero.recordedRounds)
        assertEquals(0, season.hero.totalStars)
        assertEquals(0, season.hero.maxStarsSum)
        assertEquals(0.0, season.hero.starCompletion, eps)
        assertEquals(0, season.hero.fullRoundCount)
        assertEquals(0.0, season.hero.fullRoundRate, eps)
        assertTrue(season.rounds.isEmpty())
        assertTrue(season.members.isEmpty())
        assertTrue(season.isEmpty)
    }

    @Test
    fun `非联赛详情直接拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            SeasonStatsCalculator.calculate(
                year = 2026,
                month = 9,
                details = StatsFixture20.warDetails(9),
                members = StatsFixture20.members,
                roster = StatsFixture20.roster,
            )
        }
    }

    @Test
    fun `重复round直接拒绝`() {
        val first = statsDetail(
            id = "l1",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(ParticipantSpec(memberId = 1, rank = 1, totalStars = 3)),
        )
        val duplicate = statsDetail(
            id = "l2",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(ParticipantSpec(memberId = 2, rank = 1, totalStars = 3)),
        )

        assertThrows(IllegalArgumentException::class.java) {
            SeasonStatsCalculator.calculate(2026, 9, listOf(first, duplicate), emptyList(), emptyList())
        }
    }

    @Test
    fun `成员身份缺失时回退最近一场展示名`() {
        val detail = statsDetail(
            id = "l1",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(
                ParticipantSpec(
                    memberId = 99,
                    rank = 1,
                    totalStars = 3,
                    attacks = listOf(AttackSpec(1, 100)),
                    playerName = "临时名",
                    rawName = "临时名",
                ),
            ),
        )

        val season = SeasonStatsCalculator.calculate(
            year = 2026,
            month = 9,
            details = listOf(detail),
            members = emptyList(),
            roster = emptyList(),
        )

        val row = season.members.single()
        assertEquals(99L, row.memberId)
        assertEquals("临时名", row.displayName)
        assertFalse(row.inRoster)
        assertEquals(1, row.appearedRounds)
        assertEquals(1, row.attackedRounds)
    }

    @Test
    fun `星数完成率超过1时clamp`() {
        // 故意让 clanTotalStars(10) 大于理论最大星(3)：口径必须 clamp 到 1，不能显示 >100%。
        val detail = statsDetail(
            id = "l1",
            type = WarType.LEAGUE,
            round = 1,
            participants = listOf(ParticipantSpec(memberId = 1, rank = 1, totalStars = 3)),
            clanTotalStars = 10,
        )

        val season = SeasonStatsCalculator.calculate(2026, 9, listOf(detail), emptyList(), emptyList())

        assertEquals(10, season.hero.totalStars)
        assertEquals(3, season.hero.maxStarsSum)
        assertEquals(1.0, season.hero.starCompletion, eps)
    }
}
