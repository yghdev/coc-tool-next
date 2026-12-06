package com.cocwar.next.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版本判定测试（PRD FR-13.1、RL-19）。
 *
 * 三条规则：只比 versionCode；同名时不提示；「跳过此版本」只压住自动检查。
 */
class UpdateDeciderTest {

    @Test
    fun `清单版本更低时判定已是最新`() {
        val decision = UpdateDecider.decide(manifest(32), 33, null, UpdateTrigger.AUTO)
        assertEquals(UpdateDecision.UpToDate, decision)
    }

    @Test
    fun `版本相同判定已是最新`() {
        val decision = UpdateDecider.decide(manifest(33), 33, null, UpdateTrigger.MANUAL)
        assertEquals(UpdateDecision.UpToDate, decision)
    }

    @Test
    fun `版本更高时提示新版本`() {
        val decision = UpdateDecider.decide(manifest(34), 33, null, UpdateTrigger.AUTO)
        assertTrue(decision is UpdateDecision.Available)
        assertEquals(34, (decision as UpdateDecision.Available).manifest.versionCode)
    }

    @Test
    fun `自动检查遇到跳过的版本不打扰`() {
        val decision = UpdateDecider.decide(manifest(34), 33, 34, UpdateTrigger.AUTO)
        assertEquals(UpdateDecision.Skipped, decision)
    }

    @Test
    fun `手动检查不受跳过影响`() {
        val decision = UpdateDecider.decide(manifest(34), 33, 34, UpdateTrigger.MANUAL)
        assertTrue(decision is UpdateDecision.Available)
    }

    @Test
    fun `跳过的是别的版本时仍然提示`() {
        val decision = UpdateDecider.decide(manifest(35), 33, 34, UpdateTrigger.AUTO)
        assertTrue(decision is UpdateDecision.Available)
    }

    private fun manifest(code: Int) = UpdateManifest(
        versionCode = code,
        versionName = "0.13.0-beta.1",
        publishedAt = null,
        notes = null,
        notesUrl = null,
        apkUrl = "https://example.com/zhanbu.apk",
        sizeBytes = 5_012_098L,
        sha256 = "fff439408526732415a16ef736c260d99623d9afec1f5c9fff9662c8725b9786",
    )
}
