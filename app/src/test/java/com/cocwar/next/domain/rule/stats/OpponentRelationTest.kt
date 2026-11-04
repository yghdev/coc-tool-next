package com.cocwar.next.domain.rule.stats

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * 进攻与本人排名的关系（PRD FR-3.3）：越位 / 对位 / 下位，未记录按对位处理。
 */
class OpponentRelationTest {

    @Test
    fun `对手序号小于本人排名 越位`() {
        assertEquals(OpponentRelation.OUT_OF_POSITION, OpponentRelation.of(ownRank = 5, opponentRank = 1))
    }

    @Test
    fun `对手序号等于本人排名 对位`() {
        assertEquals(OpponentRelation.SAME_POSITION, OpponentRelation.of(ownRank = 5, opponentRank = 5))
    }

    @Test
    fun `对手序号大于本人排名 下位`() {
        assertEquals(OpponentRelation.DOWN_POSITION, OpponentRelation.of(ownRank = 5, opponentRank = 9))
    }

    @Test
    fun `未记录对手序号按对位处理`() {
        assertEquals(OpponentRelation.SAME_POSITION, OpponentRelation.of(ownRank = 5, opponentRank = null))
    }

    @Test
    fun `边界 排名1打对手1是对位 排名1打对手2是下位`() {
        assertEquals(OpponentRelation.SAME_POSITION, OpponentRelation.of(1, 1))
        assertEquals(OpponentRelation.DOWN_POSITION, OpponentRelation.of(1, 2))
        assertEquals(OpponentRelation.OUT_OF_POSITION, OpponentRelation.of(50, 49))
    }

    @Test
    fun `非法入参直接拒绝`() {
        assertThrows(IllegalArgumentException::class.java) { OpponentRelation.of(ownRank = 0, opponentRank = 1) }
        assertThrows(IllegalArgumentException::class.java) { OpponentRelation.of(ownRank = 1, opponentRank = 0) }
        assertThrows(IllegalArgumentException::class.java) { OpponentRelation.of(ownRank = 1, opponentRank = 51) }
    }
}
