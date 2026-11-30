package cococr.roster

import java.io.File

/** 与真值 Roster.csv 的逐行对比与 markdown 报告。 */
object RosterReport {

    data class TruthRow(val name: String, val role: String)

    data class RowDiff(
        val rank: Int,
        val truthName: String,
        val gotName: String,
        val truthRole: String,
        val gotRole: String,
    ) {
        val nameStrict: Boolean get() = normalize(truthName) == normalize(gotName)
        val nameLoose: Boolean get() = normalizeLoose(truthName) == normalizeLoose(gotName)
        val roleOk: Boolean get() = normalize(truthRole) == normalize(gotRole)
    }

    data class Comparison(
        val truthCount: Int,
        val gotCount: Int,
        val nameStrict: Int,
        val nameLoose: Int,
        val roleOk: Int,
        val diffs: List<RowDiff>,
    )

    fun loadTruth(path: String): List<TruthRow> {
        val text = File(path).readText(Charsets.UTF_8)
        return text.lineSequence()
            .map { it.trim().trimStart('\uFEFF') }
            .filter { it.isNotEmpty() }
            .dropWhile { it.startsWith("名字") || it.startsWith("name", ignoreCase = true) }
            .map { line ->
                val parts = line.split(',')
                TruthRow(parts.getOrElse(0) { "" }.trim(), parts.getOrElse(1) { "" }.trim())
            }
            .filter { it.name.isNotEmpty() }
            .toList()
    }

    fun compare(got: List<RosterLine>, truth: List<TruthRow>): Comparison {
        val byRank = got.associateBy { it.rank }
        val diffs = ArrayList<RowDiff>()
        var strict = 0
        var loose = 0
        var roleOk = 0
        for ((index, expected) in truth.withIndex()) {
            val actual = byRank[index + 1]
            val diff = RowDiff(index + 1, expected.name, actual?.name ?: "", expected.role, actual?.role ?: "")
            if (diff.nameStrict) strict++
            if (diff.nameLoose) loose++
            if (diff.roleOk) roleOk++
            if (!diff.nameStrict || !diff.roleOk) diffs += diff
        }
        return Comparison(truth.size, got.size, strict, loose, roleOk, diffs)
    }

    fun toMarkdown(
        title: String,
        pipeline: RosterPipeline,
        result: RosterScanResult,
        comparison: Comparison?,
        extra: Map<String, String> = emptyMap(),
    ): String = buildString {
        appendLine("# " + title)
        appendLine()
        appendLine("| 项 | 值 |")
        appendLine("| --- | --- |")
        appendLine("| 流水线 | " + pipeline.name + " |")
        appendLine("| 请求数 | " + result.requestCount + " |")
        appendLine("| 输出行数 | " + result.rows.size + " |")
        extra.forEach { (k, v) -> appendLine("| " + k + " | " + v + " |") }
        if (comparison != null) {
            appendLine("| 真值行数 | " + comparison.truthCount + " |")
            appendLine("| 名字 strict | " + comparison.nameStrict + "/" + comparison.truthCount + " |")
            appendLine("| 名字 归一化 | " + comparison.nameLoose + "/" + comparison.truthCount + " |")
            appendLine("| 职位 | " + comparison.roleOk + "/" + comparison.truthCount + " |")
        }
        appendLine()
        if (result.frameDebug.isNotEmpty()) {
            appendLine("## 诊断")
            appendLine()
            result.frameDebug.forEach { appendLine("- " + it) }
            appendLine()
        }
        if (comparison != null && comparison.diffs.isNotEmpty()) {
            appendLine("## 差异行")
            appendLine()
            appendLine("| 名次 | 真值名字 | 识别名字 | 真值职位 | 识别职位 | 名字 | 职位 |")
            appendLine("| --- | --- | --- | --- | --- | --- | --- |")
            comparison.diffs.forEach { d ->
                appendLine(
                    "| " + d.rank + " | " + d.truthName + " | " + d.gotName + " | " +
                        d.truthRole + " | " + d.gotRole + " | " + nameMark(d) + " | " +
                        (if (d.roleOk) "OK" else "差异") + " |",
                )
            }
        }
        appendLine()
        appendLine("## 输出行")
        appendLine()
        appendLine("| 名次 | 名字 | 职位 | 来源 |")
        appendLine("| --- | --- | --- | --- |")
        result.rows.forEach { appendLine("| " + it.rank + " | " + it.name + " | " + it.role + " | " + it.source + " |") }
    }

    private fun nameMark(d: RowDiff): String = when {
        d.nameStrict -> "OK"
        d.nameLoose -> "归一化"
        else -> "差异"
    }

    private fun normalize(s: String): String = s.trim().replace('\u00A0', ' ')

    private fun normalizeLoose(s: String): String =
        normalize(s).lowercase().replace(Regex("[\\s.,，。、;；:：]"), "")
}
