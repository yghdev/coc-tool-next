package com.cocwar.next.domain.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class ScreenshotKindDecisionTest {

    @Test
    fun `绿行达标优先判花名册`() {
        assertEquals(ScreenshotKind.ROSTER, ScreenshotKindDecision.decide(3, 0).kind)
        assertEquals(ScreenshotKind.ROSTER, ScreenshotKindDecision.decide(6, 6).kind)
    }

    @Test
    fun `绿行不足时金行达标判战报`() {
        assertEquals(ScreenshotKind.WAR, ScreenshotKindDecision.decide(2, 5).kind)
    }

    @Test
    fun `两类都不足判未分类`() {
        assertEquals(ScreenshotKind.UNKNOWN, ScreenshotKindDecision.decide(2, 2).kind)
        assertEquals(ScreenshotKind.UNKNOWN, ScreenshotKindDecision.decide(0, 0).kind)
    }

    @Test
    fun `存储值非法时回退未分类`() {
        assertEquals(ScreenshotKind.UNKNOWN, ScreenshotKind.fromStorage(null))
        assertEquals(ScreenshotKind.UNKNOWN, ScreenshotKind.fromStorage("BOGUS"))
        assertEquals(ScreenshotKind.ROSTER, ScreenshotKind.fromStorage("ROSTER"))
    }
}
