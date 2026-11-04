package com.cocwar.next.domain.rule.stats

import com.cocwar.next.domain.model.LinkStatus
import com.cocwar.next.domain.rule.stats.fixtures.StatsFixture20
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 待确认身份计数（PRD FR-4.6）：只计数 pending 参战记录，不改变任何口径。
 */
class PendingIdentityCounterTest {

    @Test
    fun `fixture 全部待确认记录数为4`() {
        assertEquals(4, PendingIdentityCounter.count(StatsFixture20.allDetails))
    }

    @Test
    fun `fixture 九月两类事件的待确认数与事件id`() {
        val warDetails = StatsFixture20.warDetails(9)
        assertEquals(1, PendingIdentityCounter.count(warDetails))
        assertEquals(listOf("war-2026-09-02"), PendingIdentityCounter.eventIds(warDetails))

        val leagueDetails = StatsFixture20.leagueDetails(9)
        assertEquals(2, PendingIdentityCounter.count(leagueDetails))
        assertEquals(listOf("league-2026-09-02"), PendingIdentityCounter.eventIds(leagueDetails))
    }

    @Test
    fun `fixture 十月联赛有一条待确认 十一月没有`() {
        assertEquals(1, PendingIdentityCounter.count(StatsFixture20.leagueDetails(10)))
        assertEquals(listOf("league-2026-10-06"), PendingIdentityCounter.eventIds(StatsFixture20.leagueDetails(10)))
        assertEquals(0, PendingIdentityCounter.count(StatsFixture20.leagueDetails(11)))
        assertTrue(PendingIdentityCounter.eventIds(StatsFixture20.leagueDetails(11)).isEmpty())
    }

    @Test
    fun `空详情返回零与空列表`() {
        assertEquals(0, PendingIdentityCounter.count(emptyList()))
        assertTrue(PendingIdentityCounter.eventIds(emptyList()).isEmpty())
    }

    @Test
    fun `事件id按createdAt升序且不重复`() {
        val later = statsDetail(
            id = "later",
            createdAt = STATS_TEST_TIME + 1000,
            participants = listOf(
                ParticipantSpec(memberId = 2, rank = 1, totalStars = 0, linkStatus = LinkStatus.PENDING),
            ),
        )
        val earlier = statsDetail(
            id = "earlier",
            createdAt = STATS_TEST_TIME,
            participants = listOf(
                ParticipantSpec(memberId = 1, rank = 1, totalStars = 0, linkStatus = LinkStatus.PENDING),
            ),
        )

        assertEquals(listOf("earlier", "later"), PendingIdentityCounter.eventIds(listOf(later, earlier)))
        assertEquals(2, PendingIdentityCounter.count(listOf(later, earlier)))
    }

    @Test
    fun `已确认身份不计数`() {
        val detail = statsDetail(
            id = "e1",
            participants = listOf(
                ParticipantSpec(memberId = 1, rank = 1, totalStars = 0, linkStatus = LinkStatus.CONFIRMED),
                ParticipantSpec(memberId = 2, rank = 2, totalStars = 0, linkStatus = LinkStatus.PENDING),
            ),
        )

        assertEquals(1, PendingIdentityCounter.count(listOf(detail)))
    }
}
