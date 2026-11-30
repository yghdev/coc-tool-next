package com.cocwar.next.feature.roster

import com.cocwar.next.domain.roster.RosterBatchParser
import org.junit.Assert.assertEquals
import org.junit.Test

class RosterBatchTextTest {

    @Test
    fun name_with_commas_is_quoted_and_survives_batch_parser() {
        val text = RosterBatchText.fromRows(
            listOf(
                cococr.roster.RosterLine(rank = -1, name = "小样,我就这样", role = "成员"),
                cococr.roster.RosterLine(rank = -1, name = "小样，全角", role = "长老"),
                cococr.roster.RosterLine(rank = -1, name = "普通", role = "成员"),
            ),
        )
        val parsed = RosterBatchParser.parse(text)
        assertEquals(listOf("小样,我就这样", "小样，全角", "普通"), parsed.entries.map { it.name })
        assertEquals(0, parsed.errors.size)
    }

    @Test
    fun plain_names_stay_unchanged() {
        assertEquals("阿蛮,首领", RosterBatchText.line("阿蛮", "首领"))
    }
}
