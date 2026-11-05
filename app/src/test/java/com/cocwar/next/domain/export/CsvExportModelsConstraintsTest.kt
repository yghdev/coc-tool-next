package com.cocwar.next.domain.export

import com.cocwar.next.domain.model.Role
import com.cocwar.next.domain.model.WarType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** CSV 导出冻结模型的 init 约束（PRD FR-8.4 / FR-1.4 哨兵值域）。 */
class CsvExportModelsConstraintsTest {

    @Test
    fun `CsvExportAttack 值域约束`() {
        val attack = CsvExportAttack(destruction = -1, opponentRank = null)
        assertEquals(-1, attack.destruction)

        assertThrows(IllegalArgumentException::class.java) { CsvExportAttack(101, null) }
        assertThrows(IllegalArgumentException::class.java) { CsvExportAttack(-2, null) }
        assertThrows(IllegalArgumentException::class.java) { CsvExportAttack(0, 0) }
        assertThrows(IllegalArgumentException::class.java) { CsvExportAttack(0, 51) }
    }

    @Test
    fun `CsvExportMember 排名名字星数与槽位约束`() {
        val member = CsvExportMember(
            rank = 1,
            name = "张三",
            role = Role.LEADER,
            totalStars = -1,
            attacks = listOf(CsvExportAttack(0, null)),
        )
        assertEquals(-1, member.totalStars)

        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(0, "张三", Role.MEMBER, 0, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(101, "张三", Role.MEMBER, 0, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(1, " ", Role.MEMBER, 0, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(1, "张三", Role.MEMBER, 7, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(1, "张三", Role.MEMBER, -2, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportMember(
                1,
                "张三",
                Role.MEMBER,
                0,
                List(3) { CsvExportAttack(0, null) },
            )
        }
    }

    @Test
    fun `CsvExportEvent id名称非空且时间非负`() {
        val event = CsvExportEvent("event-1", "0260901", WarType.WAR, 0L, emptyList())
        assertEquals(WarType.WAR, event.type)

        assertThrows(IllegalArgumentException::class.java) {
            CsvExportEvent(" ", "0260901", WarType.WAR, 0L, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportEvent("event-1", " ", WarType.WAR, 0L, emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CsvExportEvent("event-1", "0260901", WarType.WAR, -1L, emptyList())
        }
    }
}
