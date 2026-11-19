package com.cocwar.next.feature.imports

/**
 * 剪贴板内容分类（UI-DESIGN-SPEC 7.7.7 外部 AI 回程）。
 *
 * 为什么需要：从外部 AI 回来时，剪贴板上可能是「识别提示词」而不是 CSV
 * （多数人会先复制提示词再粘给 AI，回程忘了换）。直接把提示词送进解析器，
 * 用户看到的是十几行看不懂的列序报错；这里先分类，用一句人话点明问题。
 */
internal sealed interface ClipboardPasteKind {

    /** 看起来是战报 CSV：多行 + 含分隔符。 */
    data class Csv(val text: String) : ClipboardPasteKind

    /** 就是识别提示词本身。 */
    data object Prompt : ClipboardPasteKind

    /** 既不像 CSV 也不像提示词（单行、无分隔符）。 */
    data object NotCsv : ClipboardPasteKind
}

/**
 * 分类剪贴板文本。
 *
 * @param promptText 当前类型的识别提示词；为 null 时跳过提示词判定
 */
internal fun classifyClipboard(text: String, promptText: String?): ClipboardPasteKind {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return ClipboardPasteKind.NotCsv
    if (promptText != null && isPromptLike(trimmed, promptText)) return ClipboardPasteKind.Prompt
    val lineCount = trimmed.lineSequence().count { it.isNotBlank() }
    val hasSeparator = trimmed.any { it == ',' || it == '\t' || it == ';' }
    return if (lineCount >= MIN_CSV_LINES && hasSeparator) {
        ClipboardPasteKind.Csv(trimmed)
    } else {
        ClipboardPasteKind.NotCsv
    }
}

/** 完全相等或包含提示词开头的一段特征串，都算「用户粘的是提示词」。 */
private fun isPromptLike(trimmed: String, promptText: String): Boolean {
    val prompt = promptText.trim()
    if (prompt.isEmpty()) return false
    if (trimmed == prompt) return true
    val signature = prompt.take(PROMPT_SIGNATURE_CHARS)
    return signature.length >= PROMPT_SIGNATURE_CHARS && trimmed.contains(signature)
}

/** CSV 至少要有表头 + 一行数据。 */
private const val MIN_CSV_LINES = 2

/** 提示词特征串长度：太短会误伤正常 CSV。 */
private const val PROMPT_SIGNATURE_CHARS = 12
