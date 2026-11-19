package cococr

/**
 * 跨平台（JVM / Android ICU / Python 对齐）Unicode 字符判断。
 *
 * 背景：桌面 JVM 的 Regex("(?U)...") 使用 UNICODE_CHARACTER_CLASS 标志，
 * 而 Android 的 ICU 正则不支持 (?U)（会抛 PatternSyntaxException）。
 * Python 端 re 的 \\s / \\w 对 str 默认就是 Unicode-aware，所以这里用显式字符
 * 判断函数实现同一语义，两端行为完全一致。
 */

/** 是否为 Python str.isspace() / re \\s 认可的 Unicode 空白字符。 */
fun isUnicodeSpace(c: Char): Boolean = when (c) {
    ' ', '\t', '\n', '\r', '\u000B', '\u000C',
    '\u001C', '\u001D', '\u001E', '\u001F',
    '\u0085', '\u00A0', '\u1680',
    '\u2028', '\u2029', '\u202F', '\u205F', '\u3000' -> true
    in '\u2000'..'\u200A' -> true
    else -> false
}

/** 是否为 Python re \\w 认可的字符：下划线、Unicode 字母或数字（含 CJK）。 */
fun isUnicodeWord(c: Char): Boolean = c == '_' || c.isLetterOrDigit()

/** 连续空白折叠为单个空格（等价 Python re.sub(r"\\s+", " ", s)）。 */
fun collapseSpaces(s: String): String {
    val sb = StringBuilder(s.length)
    var pending = false
    for (c in s) {
        if (isUnicodeSpace(c)) {
            pending = true
        } else {
            if (pending) {
                sb.append(' ')
                pending = false
            }
            sb.append(c)
        }
    }
    if (pending) sb.append(' ')
    return sb.toString()
}

/** 删除开头一次「2~3 位数字且紧随字符不是数字/空白」（等价 Python re.sub(r"^\\d{2,3}(?=[^\\d\\s])", "", s, count=1)，贪婪回溯语义）。 */
fun stripGluedTrophy(s: String): String {
    var i = 0
    while (i < s.length && i < 3 && s[i].isDigit()) i++
    if (i < 2) return s
    val strip = when {
        i == 3 && !s[3].isDigit() && !isUnicodeSpace(s[3]) -> 3
        !s[2].isDigit() && !isUnicodeSpace(s[2]) -> 2
        else -> return s
    }
    return s.substring(strip)
}

/** 删除所有非 [\\w\u4e00-\u9fff] 字符（等价 Python re.sub(r"[^\\w\u4e00-\\u9fff]+", "", s)）。 */
fun stripNonWord(s: String): String {
    val sb = StringBuilder(s.length)
    for (c in s) {
        if (isUnicodeWord(c) || c in '\u4e00'..'\u9fff') sb.append(c)
    }
    return sb.toString()
}

/** 删除开头一次「最多 3 位数字 + 至少一个空白」（等价 Python re.sub(r"^\d{1,3}\\s+", "", s, count=1)）。 */
fun stripLeadingTrophy(s: String): String {
    var i = 0
    var digits = 0
    while (i < s.length && digits < 3 && s[i].isDigit()) {
        i++
        digits++
    }
    if (digits == 0 || i >= s.length || !isUnicodeSpace(s[i])) return s
    while (i < s.length && isUnicodeSpace(s[i])) i++
    return s.substring(i)
}
