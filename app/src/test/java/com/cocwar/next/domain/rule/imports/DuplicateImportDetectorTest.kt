package com.cocwar.next.domain.rule.imports

import com.cocwar.next.domain.model.EventSignature
import com.cocwar.next.domain.model.WarType
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 重复导入检测（PRD FR-1.7）：同类型 + 同东八区自然日 + 成员名重合 ≥80%。 */
class DuplicateImportDetectorTest {

    private val offset = ZoneOffset.ofHours(8)
    private val day: Long = LocalDate.of(2026, 3, 15)
        .atTime(12, 0)
        .toInstant(offset)
        .toEpochMilli()

    private fun signature(
        id: String = "evt-1",
        name: String = "0260315",
        type: WarType = WarType.WAR,
        createdAt: Long = day,
        names: Set<String> = setOf("甲", "乙", "丙", "丁"),
    ) = EventSignature(id, name, type, createdAt, names)

    @Test
    fun `同类型同日且成员完全一致返回 100% 候选`() {
        val candidate = DuplicateImportDetector.detect(
            type = WarType.WAR,
            createdAt = day,
            memberRawNames = listOf("甲", "乙", "丙", "丁"),
            existing = listOf(signature()),
        )

        assertNotNull(candidate)
        assertEquals("evt-1", candidate!!.eventId)
        assertEquals(1.0, candidate.overlap, 0.0001)
    }

    @Test
    fun `类型不同不提示`() {
        val candidate = DuplicateImportDetector.detect(
            type = WarType.LEAGUE,
            createdAt = day,
            memberRawNames = listOf("甲", "乙", "丙", "丁"),
            existing = listOf(signature(type = WarType.WAR)),
        )

        assertNull(candidate)
    }

    @Test
    fun `不同自然日不提示（含跨 UTC 日但同东八区日）`() {
        val nextDay = LocalDate.of(2026, 3, 16).atTime(0, 30).toInstant(offset).toEpochMilli()
        assertNull(
            DuplicateImportDetector.detect(
                type = WarType.WAR,
                createdAt = nextDay,
                memberRawNames = listOf("甲", "乙", "丙", "丁"),
                existing = listOf(signature(createdAt = day)),
            ),
        )

        // UTC 仍是 3/14，但东八区已是 3/15 → 与 day 同日。
        val utcPreviousDay = LocalDate.of(2026, 3, 15).atTime(1, 0).toInstant(offset).toEpochMilli()
        assertTrue(DuplicateImportDetector.isSameDayUtc8(utcPreviousDay, day))
    }

    @Test
    fun `Jaccard 重合度恰好 80% 触发提示`() {
        // 4/5 = 0.8
        val candidate = DuplicateImportDetector.detect(
            type = WarType.WAR,
            createdAt = day,
            memberRawNames = listOf("甲", "乙", "丙", "丁"),
            existing = listOf(signature(names = setOf("甲", "乙", "丙", "丁", "戊"))),
        )

        assertNotNull(candidate)
        assertEquals(0.8, candidate!!.overlap, 0.0001)
    }

    @Test
    fun `低于 80% 不提示`() {
        // 4/6 ≈ 0.667
        assertNull(
            DuplicateImportDetector.detect(
                type = WarType.WAR,
                createdAt = day,
                memberRawNames = listOf("甲", "乙", "丙", "丁", "戊", "己"),
                existing = listOf(signature(names = setOf("甲", "乙", "丙", "丁", "庚", "辛"))),
            ),
        )
    }

    @Test
    fun `多个候选取重合度最高者`() {
        val candidate = DuplicateImportDetector.detect(
            type = WarType.WAR,
            createdAt = day,
            memberRawNames = listOf("甲", "乙", "丙", "丁", "戊"),
            existing = listOf(
                signature(id = "low", names = setOf("甲", "乙", "丙", "丁", "X")), // 0.8
                signature(id = "high", names = setOf("甲", "乙", "丙", "丁", "戊")), // 1.0
            ),
        )

        assertEquals("high", candidate!!.eventId)
    }

    @Test
    fun `双方成员为空不提示`() {
        assertNull(
            DuplicateImportDetector.detect(
                type = WarType.WAR,
                createdAt = day,
                memberRawNames = emptyList(),
                existing = listOf(signature(names = emptySet())),
            ),
        )
    }

    @Test
    fun `成员名按原始名精确比较不做模糊归一`() {
        val candidate = DuplicateImportDetector.detect(
            type = WarType.WAR,
            createdAt = day,
            memberRawNames = listOf("甲", "乙", "丙", "丁"),
            existing = listOf(signature(names = setOf("甲", "乙", "丙", "丁 "))), // 尾空格不同
        )

        // 4 个中 3 个精确命中：Jaccard 3/5=0.6，不提示。
        assertNull(candidate)
    }
}
