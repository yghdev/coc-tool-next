package cococr.roster

import java.io.File
import java.security.MessageDigest

/**
 * 联网 OCR 的唯一接缝。
 *
 * 一期提供 [PendingRosterOcrGateway]（占位，明确失败）与
 * [DirectoryRosterOcrGateway]（离线读文本，用来跑通解析/合并/报告）。
 * 后续接入真实供应商时新增一个实现即可，流水线与 App 都不用改。
 */
interface RosterOcrGateway {
    fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse
}

/** 占位：明确失败，不伪造结果。 */
class PendingRosterOcrGateway : RosterOcrGateway {
    override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse =
        throw RosterOcrPendingException(
            "联网 OCR 尚未接入（占位）。请用 --text-dir 提供离线 OCR 文本，或实现 RosterOcrGateway。",
        )
}

/** 离线文本网关：读取 <id>.txt，用于无网络调试与回归。 */
class DirectoryRosterOcrGateway(private val directory: File) : RosterOcrGateway {
    override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse {
        val file = File(directory, safeId(request.id) + ".txt")
        if (!file.isFile) throw RosterOcrPendingException("缺少离线 OCR 文本：" + file.path)
        return RosterOcrResponse(file.readText(Charsets.UTF_8), provider = "directory")
    }
}

/** 缓存装饰器：按 PNG 内容哈希 + 请求 id 缓存文本，接在线引擎后重复调试不再计费。 */
class CachingRosterOcrGateway(
    private val delegate: RosterOcrGateway,
    private val cacheDirectory: File,
) : RosterOcrGateway {
    override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse {
        cacheDirectory.mkdirs()
        val key = sha256(png) + "-" + safeId(request.id)
        val file = File(cacheDirectory, key + ".txt")
        if (file.isFile) return RosterOcrResponse(file.readText(Charsets.UTF_8), provider = "cache")
        val response = delegate.recognize(request, png)
        file.writeText(response.text, Charsets.UTF_8)
        return response
    }
}

fun safeId(id: String): String = id.replace(Regex("[^A-Za-z0-9_.-]"), "_")

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
