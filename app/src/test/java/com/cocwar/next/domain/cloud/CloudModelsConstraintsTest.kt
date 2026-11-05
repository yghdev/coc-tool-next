package com.cocwar.next.domain.cloud

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 云端领域模型 init 约束（M4）；解析器/CSV/prompt 的输出都按这些约束构造。
 */
class CloudModelsConstraintsTest {

    @Test
    fun `CloudAttackRow 值域约束`() {
        val attack = CloudAttackRow(destruction = 100, opponentRank = 1, rawStars = 3)
        assertEquals(100, attack.destruction)
        assertEquals(1, attack.opponentRank)
        assertEquals(3, attack.rawStars)

        assertThrows(IllegalArgumentException::class.java) {
            CloudAttackRow(destruction = 101, opponentRank = null, rawStars = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudAttackRow(destruction = -2, opponentRank = null, rawStars = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudAttackRow(destruction = 0, opponentRank = 0, rawStars = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudAttackRow(destruction = 0, opponentRank = 51, rawStars = null)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudAttackRow(destruction = 0, opponentRank = null, rawStars = 4)
        }
    }

    @Test
    fun `CloudWarRow 排名名字星数约束`() {
        val row = CloudWarRow(rank = 1, name = "张三", totalStars = -1, attacks = emptyList())
        assertEquals(-1, row.totalStars)
        assertEquals(100, CloudWarRow.MAX_WAR_RANK)

        assertThrows(IllegalArgumentException::class.java) {
            CloudWarRow(rank = 0, name = "张三", totalStars = 0, attacks = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudWarRow(rank = 101, name = "张三", totalStars = 0, attacks = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudWarRow(rank = 1, name = " ", totalStars = 0, attacks = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudWarRow(rank = 1, name = "张三", totalStars = 7, attacks = emptyList())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CloudWarRow(rank = 1, name = "张三", totalStars = 0, attacks = List(3) { attack(0) })
        }
    }

    @Test
    fun `CloudRosterRow 名字非空`() {
        assertEquals(Role.ELDER, CloudRosterRow("王五", Role.ELDER).role)
        assertThrows(IllegalArgumentException::class.java) { CloudRosterRow("", Role.MEMBER) }
        assertThrows(IllegalArgumentException::class.java) { CloudRosterRow("  ", Role.MEMBER) }
    }

    @Test
    fun `CloudParseResult 成功与失败可判别`() {
        val success: CloudParseResult<List<CloudWarRow>> =
            CloudParseResult.Success(listOf(warRow(1, "张三")))
        assertTrue(success is CloudParseResult.Success)
        assertEquals(1, (success as CloudParseResult.Success).value.size)

        val failure: CloudParseResult<List<CloudWarRow>> = CloudParseResult.Failure("坏了")
        assertTrue(failure is CloudParseResult.Failure)
        assertEquals("坏了", (failure as CloudParseResult.Failure).message)
    }

    @Test
    fun `CloudPromptTask 覆盖战报与花名册`() {
        assertEquals(2, CloudPromptTask.entries.size)
        assertEquals(CloudPromptTask.WAR_REPORT, CloudPromptTask.valueOf("WAR_REPORT"))
        assertEquals(CloudPromptTask.ROSTER, CloudPromptTask.valueOf("ROSTER"))
    }

    @Test
    fun `默认提示词包含两个占位符常量`() {
        assertTrue(CloudPrompts.DEFAULT_WAR_PROMPT.contains(CloudPrompts.PLACEHOLDER_ROSTER))
        assertTrue(CloudPrompts.DEFAULT_WAR_PROMPT.contains(CloudPrompts.PLACEHOLDER_IMAGE_COUNT))
        assertTrue(CloudPrompts.DEFAULT_ROSTER_PROMPT.contains(CloudPrompts.PLACEHOLDER_ROSTER))
        assertTrue(CloudPrompts.WAR_OUTPUT_CONTRACT.contains("rows"))
        assertTrue(CloudPrompts.ROSTER_OUTPUT_CONTRACT.contains("members"))
    }

    private fun attack(destruction: Int) =
        CloudAttackRow(destruction = destruction, opponentRank = null, rawStars = null)

    private fun warRow(rank: Int, name: String) =
        CloudWarRow(rank = rank, name = name, totalStars = 0, attacks = emptyList())
}
