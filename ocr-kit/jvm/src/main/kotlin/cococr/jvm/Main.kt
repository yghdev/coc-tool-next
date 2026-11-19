package cococr.jvm

import cococr.CocOcr
import cococr.DeepSeekProvider
import cococr.OcrProvider
import cococr.QwenProvider
import cococr.StarCnn
import cococr.WarFrame
import cococr.jvm.JvmImage.Companion.load

/**
 * CLI 入口：
 *   ocr  [--out <dir>] <png...>          单引擎识别，输出识别原文（--out 同时存盘）
 *   full [--roster <txt|csv>] [--out <dir>] [--csv <file>] <png...>
 *                                        裁剪+数星+OCR+解析+校验（可疑行用备选引擎
 *                                        整帧重识别修复）+合并，输出 CSV 行
 * 引擎选择：DASHSCOPE_API_KEY 主用 qwen；DEEPSEEK_API_KEY 主用 deepseek；
 * 另一把 key 作为可疑行兜底引擎（只有一把 key 时无兜底）。
 * CSV 约定（与 App/真值一致）：未使用的进攻对手序号写 0；缺失摧毁率写 -1。
 */
fun main(args: Array<String>) {
    var cmd: String? = null
    var rosterPath: String? = null
    var outDir: String? = null
    var csvPath: String? = null
    val files = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "ocr", "full" -> cmd = args[i]
            "--roster" -> rosterPath = args[++i]
            "--out" -> outDir = args[++i]
            "--csv" -> csvPath = args[++i]
            else -> files.add(args[i])
        }
        i++
    }
    if (cmd == null || files.isEmpty()) {
        println("用法: ocr-kit <ocr|full> [--roster <txt|csv>] [--out <dir>] [--csv <file>] <png...>")
        return
    }
    val (provider, fallback) = pickProviders()
    val cnn = StarCnn.fromResource()
    val roster = rosterPath?.let { loadRoster(it) } ?: emptyList()

    when (cmd) {
        "ocr" -> {
            outDir?.let { java.io.File(it).mkdirs() }
            for (f in files) {
                val png = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(f))
                val r = provider.recognize(png, java.io.File(f).name)
                println("=== " + f + " [" + r.status + " finish=" + r.finishReason + " " + r.elapsedMs + "ms] ===")
                println(r.text)
                if (outDir != null) {
                    val name = java.io.File(f).nameWithoutExtension + ".txt"
                    java.io.File(outDir, name).writeText(r.text, Charsets.UTF_8)
                }
            }
        }
        "full" -> {
            if (outDir != null) java.io.File(outDir).mkdirs()
            val frames = files.map { WarFrame(java.io.File(it).name, load(it)) }
            val res = CocOcr.fullScan(cnn, provider, frames, roster, PngEncoderJvm(), { name, text ->
                java.io.File(outDir, name.substringBeforeLast('.') + ".txt").writeText(text, Charsets.UTF_8)
            }, fallback, { name, text ->
                java.io.File(outDir, name.substringBeforeLast('.') + ".fb.txt").writeText(text, Charsets.UTF_8)
            })
            for (d in res.frameDebug) println("% " + d)
            val joined = res.rows.joinToString("\n") { l -> l.joinToString(",") { CocOcr.csvField(it) } } + "\n"
            if (csvPath != null) java.io.File(csvPath).writeText(joined, Charsets.UTF_8)
            for (l in res.rows) println(l.joinToString(",") { CocOcr.csvField(it) })
        }
        else -> println("未知命令 " + cmd)
    }
}

/** 主引擎 + 兜底引擎（另一家），只有一把 key 时兜底为空。 */
fun pickProviders(): Pair<OcrProvider, OcrProvider?> {
    val dashscope = System.getenv("DASHSCOPE_API_KEY")
    val deepseek = System.getenv("DEEPSEEK_API_KEY")
    return when {
        !dashscope.isNullOrBlank() -> Pair(
            QwenProvider(dashscope, transport = JvmTransport()),
            deepseek?.takeIf { it.isNotBlank() }?.let { DeepSeekProvider(it, transport = JvmTransport()) },
        )
        !deepseek.isNullOrBlank() -> Pair(
            DeepSeekProvider(deepseek, transport = JvmTransport()),
            dashscope?.takeIf { it.isNotBlank() }?.let { QwenProvider(it, transport = JvmTransport()) },
        )
        else -> error("未找到 DASHSCOPE_API_KEY / DEEPSEEK_API_KEY 环境变量")
    }
}

/** roster 文件：txt 每行一名；csv 取第一列（跳表头）。 */
fun loadRoster(path: String): List<String> {
    val text = java.io.File(path).readText(Charsets.UTF_8)
    return text.lineSequence()
        .map { it.split(",").firstOrNull() ?: "" }
        .map { it.trim().trimStart('\uFEFF') }
        .filter { it.isNotEmpty() && !it.contains("成员名") }
        .toList()
}

/** JVM PNG 编码：crop 结果一定是 JvmImage。 */
class PngEncoderJvm : cococr.PngEncoder {
    override fun encode(im: cococr.RgbImage): ByteArray = (im as JvmImage).toPngBytes()
}
