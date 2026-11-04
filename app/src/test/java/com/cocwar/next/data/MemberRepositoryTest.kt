package com.cocwar.next.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.cocwar.next.core.database.WarToolDatabase
import com.cocwar.next.data.repository.MemberRepositoryImpl
import com.cocwar.next.domain.repository.MemberInUseException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 成员身份仓储测试（PRD 4.2.2 / 4.6 / 4.8）。
 *
 * 身份是永久概念：插入必须返回自增 id；删除有历史的身份必须被数据库 RESTRICT
 * 拒绝并翻译成 [MemberInUseException]，而不是悄悄删掉身份让历史统计断链。
 */
@RunWith(AndroidJUnit4::class)
class MemberRepositoryTest {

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
    fun `插入成员返回带自增 id 的对象`() = runBlocking {
        val draft = TestData.member(canonicalName = "余味", key = "uuid-余味")

        val saved = repository.insertMember(draft)

        assertTrue("自增 id 必须回填", saved.id > 0L)
        assertEquals("uuid-余味", saved.key)
        assertEquals("余味", saved.canonicalName)
        assertEquals(TestData.MARCH_2026_START, saved.createdAt)
        assertEquals(saved, repository.getById(saved.id))
    }

    @Test
    fun `插入已落库的对象被拒绝`() = runBlocking {
        val saved = repository.insertMember(TestData.member(canonicalName = "余味"))

        val failure = runCatching { repository.insertMember(saved) }.exceptionOrNull()

        assertTrue("只接受 id=0 的新身份", failure is IllegalArgumentException)
    }

    @Test
    fun `key 重复抛清晰异常`() = runBlocking {
        repository.insertMember(TestData.member(canonicalName = "余味", key = "uuid-1"))

        val failure = runCatching {
            repository.insertMember(TestData.member(canonicalName = "余味1", key = "uuid-1"))
        }.exceptionOrNull()

        assertTrue("期望 IllegalStateException，实际：${failure ?: "插入成功"}", failure is IllegalStateException)
        assertTrue("异常信息必须点明 key 冲突", failure!!.message.orEmpty().contains("key"))
        assertEquals(1, db.rowCount("members"))
    }

    @Test
    fun `canonicalName 重复抛清晰异常`() = runBlocking {
        repository.insertMember(TestData.member(canonicalName = "余味", key = "uuid-1"))

        val failure = runCatching {
            repository.insertMember(TestData.member(canonicalName = "余味", key = "uuid-2"))
        }.exceptionOrNull()

        assertTrue("期望 IllegalStateException，实际：${failure ?: "插入成功"}", failure is IllegalStateException)
        assertTrue(
            "异常信息必须点明 canonicalName 冲突",
            failure!!.message.orEmpty().contains("canonicalName"),
        )
        assertEquals(1, db.rowCount("members"))
    }

    @Test
    fun `按 id key 与显示名查询`() = runBlocking {
        val saved = repository.insertMember(
            TestData.member(canonicalName = "余味", key = "uuid-余味"),
        )

        assertEquals(saved, repository.getById(saved.id))
        assertEquals(saved, repository.getByKey("uuid-余味"))
        assertEquals(saved, repository.findByCanonicalName("余味"))
        assertNull(repository.getById(saved.id + 1))
        assertNull(repository.getByKey("missing-key"))
        assertNull(repository.findByCanonicalName("不存在"))
    }

    @Test
    fun `观察成员列表与计数随写入更新`() = runBlocking {
        repository.observeMemberCount().test {
            assertEquals(0, awaitItem())
            val saved = repository.insertMember(TestData.member(canonicalName = "余味"))
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        repository.observeMembers().test {
            val members = awaitItem()
            assertEquals(listOf("余味"), members.map { it.canonicalName })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `删除有历史战报的成员抛 MemberInUseException`() = runBlocking {
        val saved = repository.insertMember(TestData.member(canonicalName = "余味"))
        val event = TestData.warEvent(id = "evt-1")
        db.insertEvent(event)
        db.insertWarMember(TestData.warMember(event.id, saved.id, rank = 1))

        val failure = runCatching { repository.deleteMember(saved.id) }.exceptionOrNull()

        assertTrue("期望 MemberInUseException，实际：${failure ?: "删除成功"}", failure is MemberInUseException)
        assertEquals(saved.id, (failure as MemberInUseException).memberId)
        assertNotNull("身份与历史都必须保留", repository.getById(saved.id))
        assertEquals(1, db.rowCount("war_members"))
    }

    @Test
    fun `删除没有历史的成员成功`() = runBlocking {
        val saved = repository.insertMember(TestData.member(canonicalName = "余味"))

        repository.deleteMember(saved.id)

        assertNull(repository.getById(saved.id))
        assertEquals(0, db.rowCount("members"))
    }
}
