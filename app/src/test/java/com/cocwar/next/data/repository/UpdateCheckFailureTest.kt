package com.cocwar.next.data.repository

import com.cocwar.next.core.platform.update.HttpStatusException
import com.cocwar.next.domain.repository.UpdateCheckFailure
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

/** 检查失败的原因映射（PRD FR-13.1 / 13.6）：404 是「渠道还没有版本」，不是断网。 */
class UpdateCheckFailureTest {

    @Test
    fun `稳定版清单不存在时给出尚未发布`() {
        assertEquals(UpdateCheckFailure.NO_RELEASE, HttpStatusException(404).toCheckFailure())
    }

    @Test
    fun `其它服务端错误仍按网络失败`() {
        assertEquals(UpdateCheckFailure.NETWORK, HttpStatusException(500).toCheckFailure())
        assertEquals(UpdateCheckFailure.NETWORK, HttpStatusException(403).toCheckFailure())
    }

    @Test
    fun `超时与普通异常按网络失败`() {
        assertEquals(UpdateCheckFailure.NETWORK, IOException("timeout").toCheckFailure())
        assertEquals(UpdateCheckFailure.NETWORK, (null as Throwable?).toCheckFailure())
    }
}
