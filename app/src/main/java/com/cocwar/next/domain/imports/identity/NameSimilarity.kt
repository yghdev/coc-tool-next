package com.cocwar.next.domain.imports.identity

import kotlin.math.max
import kotlin.math.min

/**
 * 名字归一化与相似度（PRD FR-1.5 的算法），**内部工具，不是对外契约**。
 *
 * 归一化顺序（PRD FR-1.5 相似度算法表）：
 * 1. 去首尾空白；
 * 2. 全角转半角（含全角空格 `\u3000`）；
 * 3. 英文字母统一小写；
 * 4. 去掉内部空白。
 *
 * 距离用 Levenshtein 编辑距离 `d`，相似度 `sim = 1 − d ÷ max(len(a), len(b))`；
 * 两者归一化后都为空时按 PRD 规定 `sim = 1`。
 *
 * **本工具只服务于相似度计算**：EXACT 判定在 [ImportIdentityMatcher] 里用
 * 「原始字符串完全相等」，不经过归一化（PRD FR-1.5 / 4.6.3）。
 *
 * 只被 [ImportIdentityMatcher] 与导入提示词（易混名对）复用；预览/UI 不应依赖本对象。
 */
internal object NameSimilarity {

    /** 归一化（PRD FR-1.5）。 */
    fun normalize(raw: String): String {
        val halfWidth = StringBuilder(raw.length)
        for (ch in raw.trim()) {
            when {
                ch == '\u3000' -> halfWidth.append(' ')
                ch in '\uFF01'..'\uFF5E' -> halfWidth.append((ch.code - 0xFEE0).toChar())
                else -> halfWidth.append(ch)
            }
        }
        return halfWidth.toString().lowercase().filterNot { it.isWhitespace() }
    }

    /**
     * 归一化后的相似度，范围 `0.0..1.0`（PRD FR-1.5）。
     *
     * 边界：两者都为空 ⇒ `1.0`（PRD 明文规定）；仅一方为空 ⇒ `0.0`。
     */
    fun similarity(a: String, b: String): Double {
        val left = normalize(a)
        val right = normalize(b)
        if (left.isEmpty() && right.isEmpty()) return 1.0
        if (left.isEmpty() || right.isEmpty()) return 0.0
        val maxLength = max(left.length, right.length)
        return 1.0 - levenshtein(left, right).toDouble() / maxLength
    }

    /** Levenshtein 编辑距离（单行滚动数组，避免 O(n·m) 内存）。 */
    private fun levenshtein(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                val substitutionCost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = min(
                    min(current[j - 1] + 1, previous[j] + 1),
                    previous[j - 1] + substitutionCost,
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
