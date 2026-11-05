package com.cocwar.next.core.platform

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 系统分享出口（PRD FR-11.4 分享截图到外部 AI、FR-8.5 月度报告）。
 *
 * 统一收口所有 `ACTION_SEND`，避免每个页面各拼一套 Intent 与异常处理。
 * 返回 boolean 而不是抛异常：没有可分享的应用是正常情况，UI 给提示即可。
 */
interface ShareGateway {

    /** 分享纯文本（月报 CSV 等）。 */
    fun shareText(text: String, chooserTitle: String): Boolean

    /** 分享图片（截图交给外部 AI / 微信）。[uri] 必须已授予读权限。 */
    fun shareImage(uri: Uri, mimeType: String, chooserTitle: String): Boolean
}

@Singleton
class AndroidShareGateway @Inject constructor(
    @ApplicationContext private val context: Context,
) : ShareGateway {

    override fun shareText(text: String, chooserTitle: String): Boolean = send(
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        },
        chooserTitle,
    )

    override fun shareImage(uri: Uri, mimeType: String, chooserTitle: String): Boolean = send(
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            // 部分接收方（微信等）要求 ClipData 携带授权，否则读不到 Uri。
            clipData = ClipData.newUri(context.contentResolver, uri.lastPathSegment, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },
        chooserTitle,
    )

    private fun send(intent: Intent, chooserTitle: String): Boolean = runCatching {
        val chooser = Intent.createChooser(intent, chooserTitle)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
