package com.cocwar.next.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.local.entity.MemberEntity
import com.cocwar.next.data.local.entity.RosterEntryEntity
import com.cocwar.next.data.repository.MemberRepositoryImpl
import com.cocwar.next.domain.model.Role
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 身份候选查询测试（PRD FR-1.5 / 4.6.3）。
 *
 * 预览页需要在「相似度并列时取 sortOrder 最小者」，所以候选顺序必须是
 * 「在册优先 → sortOrder 升序 → id 升序」，不能交给调用方再猜。
 * 未命中任何候选的离队成员也必须出现在列表里（离队成员可能回归）。
 */
@RunWith(AndroidJUnit4::class)
class MemberIdentityCandidatesTest {

    private lateinit var db: WarToolDatabase
    private lateinit var repository: MemberRepositoryImpl

    @Before
    fun setUp() {
        db = TestDatabase.create()
        repository = MemberRepositoryImpl(db.memberDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `在册成员优先且按 sortOrder 升序`() = runBlocking {
        val memberA = insertMember("余味甲")
        val memberB = insertMember("余味乙")
        val memberC = insertMember("余味丙")
        val memberD = insertMember("余味丁")
        db.rosterDao().insert(rosterEntry(memberB, Role.ELDER, sortOrder = 2048))
        db.rosterDao().insert(rosterEntry(memberC, Role.LEADER, sortOrder = 1024))

        val candidates = repository.getIdentityCandidates()

        assertEquals(
            "在册优先（C=1024, B=2048）→ 离队按 id（A, D）",
            listOf(memberC, memberB, memberA, memberD),
            candidates.map { it.memberId },
        )
        assertEquals(listOf("余味丙", "余味乙", "余味甲", "余味丁"), candidates.map { it.canonicalName })
        assertEquals(listOf(true, true, false, false), candidates.map { it.inRoster })
        assertEquals(listOf(1024, 2048, null, null), candidates.map { it.sortOrder })
        assertEquals(listOf(Role.LEADER, Role.ELDER, null, null), candidates.map { it.role })
    }

    @Test
    fun `在册成员即使 sortOrder 很大也排在离队成员之前`() = runBlocking {
        val outOfRoster = insertMember("离队成员")
        val inRosterWithBigOrder = insertMember("在册成员")
        db.rosterDao().insert(rosterEntry(inRosterWithBigOrder, Role.MEMBER, sortOrder = 9999))

        val candidates = repository.getIdentityCandidates()

        assertEquals(listOf(inRosterWithBigOrder, outOfRoster), candidates.map { it.memberId })
        assertEquals(true, candidates[0].inRoster)
        assertNull(candidates[1].role)
    }

    @Test
    fun `离队成员按 id 稳定排序`() = runBlocking {
        val first = insertMember("离队一")
        val second = insertMember("离队二")
        val inRoster = insertMember("在册")
        db.rosterDao().insert(rosterEntry(inRoster, Role.CO_LEADER, sortOrder = 1024))

        val candidates = repository.getIdentityCandidates()

        assertEquals(
            listOf(inRoster, first, second),
            candidates.map { it.memberId },
        )
        assertTrue("离队成员的 inRoster 必须是 false", candidates.drop(1).none { it.inRoster })
    }

    @Test
    fun `非法职位取值 failure-fast 抛错而不是静默降级`() = runBlocking {
        // 故意不注册约束触发器：模拟库内出现非法 wire 值（例如外部写入/未来迁移），
        // 候选查询必须直接失败，不能把「长老」静默显示成「成员」。
        val rawDb = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            WarToolDatabase::class.java,
        )
            .allowMainThreadQueries()
            .build()
        try {
            val memberId = rawDb.memberDao().insert(
                MemberEntity(
                    key = "uuid-illegal-role",
                    canonicalName = "余味",
                    createdAt = TestData.MARCH_2026_START,
                ),
            )
            rawDb.rosterDao().insert(
                RosterEntryEntity(
                    memberId = memberId,
                    role = "vip",
                    joinedAt = TestData.MARCH_2026_START,
                    sortOrder = 1024,
                ),
            )

            val failure = runCatching { MemberRepositoryImpl(rawDb.memberDao()).getIdentityCandidates() }
                .exceptionOrNull()

            assertTrue("期望 IllegalArgumentException，实际：${failure ?: "静默通过"}", failure is IllegalArgumentException)
            assertTrue(failure!!.message.orEmpty().contains("vip"))
        } finally {
            rawDb.close()
        }
    }

    private suspend fun insertMember(canonicalName: String): Long =
        db.insertMember(TestData.member(canonicalName = canonicalName))

    private fun rosterEntry(memberId: Long, role: Role, sortOrder: Int): RosterEntryEntity =
        RosterEntryEntity(
            memberId = memberId,
            role = role.wireValue,
            joinedAt = TestData.MARCH_2026_START,
            sortOrder = sortOrder,
        )
}
