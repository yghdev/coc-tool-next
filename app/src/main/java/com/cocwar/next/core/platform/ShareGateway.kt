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

    /**
     * 分享一组图片（滚动截屏的同一批），可附带文本（提示词）。
     *
     * 单张走 `ACTION_SEND`，多张走 `ACTION_SEND_MULTIPLE`；[text] 放 `EXTRA_TEXT`，
     * 外部 AI 应用支持时会直接填入输入框（不支持时由调用方同时放入剪贴板兵底）。
     */
    fun shareImages(
        uris: List<Uri>,
        mimeType: String,
        text: String?,
        chooserTitle: String,
    ): Boolean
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

    override fun shareImage(uri: Uri, mimeType: String, chooserTitle: String): Boolean =
        shareImages(listOf(uri), mimeType, text = null, chooserTitle = chooserTitle)

    override fun shareImages(
        uris: List<Uri>,
        mimeType: String,
        text: String?,
        chooserTitle: String,
    ): Boolean {
        if (uris.isEmpty()) return false
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }.apply {
            type = mimeType
            if (!text.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, text)
            // 部分接收方（微信等）要求 ClipData 携带授权，否则读不到 Uri。
            // 多图必须把每个 Uri 都放进 ClipData，否则系统只授权第一个。
            clipData = ClipData(
                "screenshots",
                arrayOf(mimeType),
                ClipData.Item(uris.first()),
            ).apply {
                uris.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return send(intent, chooserTitle)
    }

    private fun send(intent: Intent, chooserTitle: String): Boolean = runCatching {
        val chooser = Intent.createChooser(intent, chooserTitle)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
