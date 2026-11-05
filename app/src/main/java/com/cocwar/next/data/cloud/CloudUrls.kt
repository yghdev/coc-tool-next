package com.cocwar.next.data.cloud

import com.cocwar.next.domain.cloud.CloudProtocol
import com.cocwar.next.domain.cloud.CloudProviderProfile

/**
 * 云端接口 URL 推导（M4）。
 *
 * 用户填写的 `baseUrl` 可能是三种形态，必须都支持：
 * 1. 域名：`https://api.deepseek.com` → `https://api.deepseek.com/v1/chat/completions`；
 * 2. 带版本：`https://api.openai.com/v1` → `.../v1/chat/completions`；
 * 3. 完整 endpoint：`https://x/v1/chat/completions` → 原样使用。
 *
 * 每个操作返回**候选 URL 列表**：404 时由客户端换下一个候选（中转服务路径不统一）。
 * 不写死任何供应商域名（默认值由 UI/配置决定）。
 */
internal object CloudUrls {

    fun messageUrls(profile: CloudProviderProfile): List<String> = when (profile.protocol) {
        CloudProtocol.OPENAI_CHAT -> candidates(profile.baseUrl, "/chat/completions")
        CloudProtocol.OPENAI_RESPONSES -> candidates(profile.baseUrl, "/responses")
        CloudProtocol.ANTHROPIC_MESSAGES -> candidates(profile.baseUrl, "/messages")
    }

    fun modelUrls(profile: CloudProviderProfile): List<String> = candidates(profile.baseUrl, "/models")

    private fun candidates(baseUrl: String, path: String): List<String> {
        val base = baseUrl.trim().trimEnd('/')
        if (base.isEmpty()) return emptyList()
        val exact = if (base.endsWith(path)) listOf(base) else emptyList()
        val roots = rootCandidates(base)
        val generated = roots.flatMap { root ->
            if (root.endsWith("/v1")) {
                listOf(root + path)
            } else {
                listOf(root + "/v1" + path, root + path)
            }
        }
        return (exact + generated).distinct()
    }

    /** 去掉已知 endpoint 后缀后的根地址候选（保证「完整 endpoint」形态也能回退到其它路径）。 */
    private fun rootCandidates(base: String): List<String> {
        val withoutEndpoint = KNOWN_ENDPOINT_SUFFIXES
            .firstOrNull { suffix -> base.endsWith(suffix) }
            ?.let { suffix -> base.removeSuffix(suffix) }
            ?: base
        return listOf(withoutEndpoint, withoutEndpoint.removeSuffix("/v1")).distinct()
    }

    private val KNOWN_ENDPOINT_SUFFIXES = listOf(
        "/chat/completions",
        "/responses",
        "/messages",
        "/models",
    )
}
