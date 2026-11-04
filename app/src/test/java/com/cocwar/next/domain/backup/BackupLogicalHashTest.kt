package com.cocwar.next.domain.backup

import com.cocwar.next.domain.model.LinkStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 内容指纹 logicalHash（PRD 7.7）。
 *
 * 锁住两件事：① 相同内容（与文件行序无关）得到相同指纹；
 * ② 排序字段（`排名` / `排序`）与三表全部列变化必须改变指纹。
 */
class BackupLogicalHashTest {

    private fun content(): BackupContent = BackupTestData.content()

    @Test
    fun `指纹是小写十六进制SHA256 64位`() {
        val hash = BackupLogicalHash.compute(content())

        assertEquals(64, hash.length)
        assertTrue("必须是小写十六进制", hash.all { it in '0'..'9' || it in 'a'..'f' })
    }

    @Test
    fun `相同内容重复计算稳定`() {
        assertEquals(BackupLogicalHash.compute(content()), BackupLogicalHash.compute(content()))
    }

    @Test
    fun `三表输入顺序不影响指纹 排序键才是权威`() {
        val events = listOf(BackupTestData.warEvent(), BackupTestData.leagueEvent())
        val members = listOf(BackupTestData.warMember(), BackupTestData.leagueMember())
        val roster = listOf(
            BackupTestData.rosterRow(nickname = "余味", sortOrder = 1024),
            BackupTestData.rosterRow(nickname = "张三", sortOrder = 2048),
        )

        val straight = BackupLogicalHash.compute(events, members, roster)
        val reversed = BackupLogicalHash.compute(events.reversed(), members.reversed(), roster.reversed())

        assertEquals("行序不重要，排序键才参与规范化排序", straight, reversed)
    }

    @Test
    fun `成员排名变化 指纹必须变化`() {
        val base = BackupLogicalHash.compute(content())
        val changed = BackupLogicalHash.compute(
            content().copy(
                members = listOf(
                    BackupTestData.warMember(rank = 2),
                    BackupTestData.leagueMember(),
                ),
            ),
        )

        assertNotEquals("PRD 7.7：排名参与计算，顺序翻了指纹必须变", base, changed)
    }

    @Test
    fun `花名册排序变化 指纹必须变化`() {
        val events = listOf(BackupTestData.warEvent())
        val members = emptyList<MembersCsvRow>()
        val base = BackupLogicalHash.compute(
            events,
            members,
            listOf(BackupTestData.rosterRow(sortOrder = 1024)),
        )
        val changed = BackupLogicalHash.compute(
            events,
            members,
            listOf(BackupTestData.rosterRow(sortOrder = 2048)),
        )

        assertNotEquals(base, changed)
    }

    @Test
    fun `三表全部列参与 任一业务字段变化都改变指纹`() {
        val events = listOf(BackupTestData.warEvent())
        val roster = listOf(BackupTestData.rosterRow())
        val baseMember = BackupTestData.warMember()
        val base = BackupLogicalHash.compute(events, listOf(baseMember), roster)

        val rawStarsChanged = BackupLogicalHash.compute(
            events,
            listOf(baseMember.copy(attack1 = baseMember.attack1?.copy(rawStars = 1))),
            roster,
        )
        val memberKeyChanged = BackupLogicalHash.compute(
            events,
            listOf(baseMember.copy(memberKey = "other-key")),
            roster,
        )
        val linkStatusChanged = BackupLogicalHash.compute(
            events,
            listOf(baseMember.copy(linkStatus = LinkStatus.PENDING)),
            roster,
        )
        val rawNameChanged = BackupLogicalHash.compute(
            events,
            listOf(baseMember.copy(rawName = "余味原")),
            roster,
        )

        assertNotEquals("原始星数参与哈希", base, rawStarsChanged)
        assertNotEquals("成员ID（稳定键）参与哈希", base, memberKeyChanged)
        assertNotEquals("关联状态参与哈希", base, linkStatusChanged)
        assertNotEquals("原始名字参与哈希", base, rawNameChanged)
    }

    @Test
    fun `事件业务字段变化 指纹变化`() {
        val member = listOf(BackupTestData.warMember())
        val roster = listOf(BackupTestData.rosterRow())
        val base = BackupLogicalHash.compute(listOf(BackupTestData.warEvent()), member, roster)
        val changed = BackupLogicalHash.compute(
            listOf(BackupTestData.warEvent(clanTotalStars = 5)),
            member,
            roster,
        )

        assertNotEquals(base, changed)
    }

    @Test
    fun `compute content 重载与三表入口一致`() {
        val content = content()

        assertEquals(
            BackupLogicalHash.compute(content.events, content.members, content.roster),
            BackupLogicalHash.compute(content),
        )
    }

    @Test
    fun `空成员表与空花名册也可计算`() {
        val hash = BackupLogicalHash.compute(listOf(BackupTestData.warEvent()), emptyList(), emptyList())

        assertEquals(64, hash.length)
        assertNotEquals(BackupLogicalHash.compute(listOf(BackupTestData.leagueEvent()), emptyList(), emptyList()), hash)
    }
}
