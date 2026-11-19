package cococr

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** 名单匹配（namematch.py 逐行移植）：繁简归一 + 去标点 + 编辑距离。 */
object NameMatch {
    // NONWORD 正则改用 UnicodeChars.stripNonWord：(?U) 标志 Android ICU 不支持。
    private val zh2CN = HashMap<String, String>()
    private val zh2Hans = HashMap<String, String>()

    @Volatile
    private var loaded = false

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            val stream = NameMatch::class.java.getResourceAsStream("/cococr/zhcdict.json")
                ?: error("zhcdict.json 资源缺失")
            val obj = Json.parseToJsonElement(stream.readBytes().decodeToString()).jsonObject
            for ((k, v) in (obj["zh2CN"] ?: error("zh2CN 缺失")).jsonObject) {
                zh2CN[k] = v.jsonPrimitive.content
            }
            for ((k, v) in (obj["zh2Hans"] ?: error("zh2Hans 缺失")).jsonObject) {
                zh2Hans[k] = v.jsonPrimitive.content
            }
            loaded = true
        }
    }

    /** 繁简归一 + 去标点 + 小写；与 zhconv convert(…, "zh-cn") 实测一致（4500 样本 0 差异）。 */
    fun canon(s0: String): String {
        ensureLoaded()
        val s = stripNonWord(s0.trim { isUnicodeSpace(it) })
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            var hit: String? = null
            var hitLen = 0
            for (l in minOf(6, s.length - i) downTo 2) {
                val k = s.substring(i, i + l)
                val v = zh2CN[k]
                if (v != null) { hit = v; hitLen = l; break }
                val vh = zh2Hans[k]
                if (vh != null) { hit = vh; hitLen = l; break }
            }
            if (hit != null) { sb.append(hit); i += hitLen }
            else { sb.append(zh2Hans[s.substring(i, i + 1)] ?: s[i]); i++ }
        }
        return sb.toString().lowercase()
    }

    /** 编辑距离（namematch.lev）。 */
    fun lev(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val cur = IntArray(b.length + 1)
        for (i in a.indices) {
            cur[0] = i + 1
            val ca = a[i]
            for (j in b.indices) {
                val cost = if (ca == b[j]) 0 else 1
                cur[j + 1] = minOf(prev[j + 1] + 1, cur[j] + 1, prev[j] + cost)
            }
            System.arraycopy(cur, 0, prev, 0, cur.size)
        }
        return prev[b.length]
    }

    data class MatchResult(val name: String, val dist: Int?)

    /** 返回 (匹配名单名, 距离)；dist null 表示不修正。距离 1 直接采纳；距离 2 需名字长且比例小。 */
    fun match(name: String, roster: List<String>): MatchResult {
        val c = canon(name)
        if (c.isEmpty()) return MatchResult(name, null)
        var bestName: String? = null
        var bestDist = -1
        var bestLen = 0
        for (r in roster) {
            val cr = canon(r)
            if (cr.isEmpty()) continue
            if (cr == c) return MatchResult(r, 0)
            val d = lev(c, cr)
            if (bestName == null || d < bestDist || (d == bestDist && cr.length > bestLen)) {
                bestName = r; bestDist = d; bestLen = cr.length
            }
        }
        if (bestName == null) return MatchResult(name, null)
        val l = maxOf(1, canon(bestName).length)
        if (bestDist == 1) return MatchResult(bestName, bestDist)
        if (bestDist == 2 && c.length >= 6 && bestDist.toDouble() / l <= 0.34) return MatchResult(bestName, bestDist)
        return MatchResult(name, null)
    }
}
