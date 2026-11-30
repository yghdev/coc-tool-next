package com.cocwar.next.support

import android.net.Uri
import com.cocwar.next.core.platform.capture.TraceStore
import java.io.File

/**
 * 溯源图目录的内存替身（PRD FR-7.7）。
 *
 * 仓库层只用到「删文件」这一个能力；测试里不需要真的落盘，
 * 记录删除过的文件名即可断言「删战报时图也删了」。
 */
class FakeTraceStore(private val root: File? = null) : TraceStore {

    /** 被请求删除的文件名（按调用顺序）。 */
    val deleted: MutableList<String> = mutableListOf()

    override fun directory(): File = root ?: File(System.getProperty("java.io.tmpdir"), "traces-fake")

    override fun absolutePath(fileName: String): String? =
        root?.let { File(it, fileName).takeIf { file -> file.isFile }?.absolutePath }

    override fun delete(fileName: String) {
        deleted += fileName
        root?.let { File(it, fileName).delete() }
    }

    override fun uriOf(fileName: String): Uri? = null
}
