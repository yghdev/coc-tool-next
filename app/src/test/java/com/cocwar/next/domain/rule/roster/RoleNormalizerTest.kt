package com.cocwar.next.domain.rule.roster

import com.cocwar.next.domain.model.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 职位归一化（PRD 6.7 / FR-6.9）：中英文、大小写、连字符 / 下划线 / 空格变体。
 */
class RoleNormalizerTest {

    @Test
    fun `中文职位归一`() {
        assertEquals(Role.LEADER, RoleNormalizer.normalize("首领"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("副首领"))
        assertEquals(Role.ELDER, RoleNormalizer.normalize("长老"))
        assertEquals(Role.ELDER, RoleNormalizer.normalize("长者"))
        assertEquals(Role.MEMBER, RoleNormalizer.normalize("成员"))
    }

    @Test
    fun `英文职位归一`() {
        assertEquals(Role.LEADER, RoleNormalizer.normalize("leader"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("coLeader"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("viceLeader"))
        assertEquals(Role.ELDER, RoleNormalizer.normalize("elder"))
        assertEquals(Role.MEMBER, RoleNormalizer.normalize("member"))
    }

    @Test
    fun `大小写分隔符与空格变体归一`() {
        assertEquals(Role.LEADER, RoleNormalizer.normalize("LEADER"))
        assertEquals(Role.LEADER, RoleNormalizer.normalize("  Leader  "))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("Co_Leader"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("co-leader"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("VICE LEADER"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("vice_leader"))
        assertEquals(Role.CO_LEADER, RoleNormalizer.normalize("副 首 领"))
        assertEquals(Role.ELDER, RoleNormalizer.normalize("ELDER"))
        assertEquals(Role.MEMBER, RoleNormalizer.normalize("Member"))
    }

    @Test
    fun `空值与无法识别的职位返回null`() {
        assertNull(RoleNormalizer.normalize(null))
        assertNull(RoleNormalizer.normalize(""))
        assertNull(RoleNormalizer.normalize("   "))
        assertNull(RoleNormalizer.normalize("长老级"))
        assertNull(RoleNormalizer.normalize("boss"))
        assertNull(RoleNormalizer.normalize("副首领级"))
        assertNull(RoleNormalizer.normalize("1"))
    }
}
