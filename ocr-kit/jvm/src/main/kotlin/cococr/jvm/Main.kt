package cococr.jvm

import cococr.CocOcr
import cococr.OcrProvider
import cococr.OcrText
import cococr.QwenProvider
import cococr.RowPrompts
import cococr.WarFrame
import cococr.jvm.JvmImage.Companion.load

/**
 * CLI 入口：
 *   ocr  [--out <dir>] <png...>          单引擎识别，输出识别原文（--out 同时存盘）
 *   full [--roster <txt|csv>] [--out <dir>] [--csv <file>] <png...>
 *                                        裁剪+OCR+解析+校验+合并，输出 CSV 行（整帧 OCR 旧路径）
 * 引擎：只用 DASHSCOPE_API_KEY（百炼 qwen3.5-ocr 单引擎，PRD v3.12 已移除 DeepSeek 兜底）。
 * CSV 约定（与 App/真值一致）：未使用的进攻对手序号写 0；缺失摧毁率写 -1。
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "roster") {
        kotlin.system.exitProcess(runRoster(args.drop(1)))
    }
    var cmd: String? = null
    var rosterPath: String? = null
    var outDir: String? = null
    var csvPath: String? = null
    val files = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "ocr", "full", "rows", "strips" -> cmd = args[i]
            "--roster" -> rosterPath = args[++i]
            "--out" -> outDir = args[++i]
            "--csv" -> csvPath = args[++i]
            else -> files.add(args[i])
        }
        i++
    }
    if (cmd == null || files.isEmpty()) {
        println("用法: ocr-kit <ocr|full|rows|strips|roster> [--roster <txt|csv>] [--out <dir>] [--csv <file>] <png...>")
        return
    }
    if (cmd == "strips") {
        kotlin.system.exitProcess(runStrips(files, outDir))
    }
    val provider = pickProvider()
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
            val res = CocOcr.fullScan(provider, frames, roster, PngEncoderJvm(), { name, text ->
                java.io.File(outDir, name.substringBeforeLast('.') + ".txt").writeText(text, Charsets.UTF_8)
            })
            for (d in res.frameDebug) println("% " + d)
            val joined = res.rows.joinToString("\n") { l -> l.joinToString(",") { CocOcr.csvField(it) } } + "\n"
            if (csvPath != null) java.io.File(csvPath).writeText(joined, Charsets.UTF_8)
            for (l in res.rows) println(l.joinToString(",") { CocOcr.csvField(it) })
        }
        "rows" -> {
            val base = pickRowProvider()
            val meter = MeteredProvider(base)
            val rowProvider: OcrProvider = meter
            if (outDir != null) java.io.File(outDir).mkdirs()
            val frames = files.map { WarFrame(java.io.File(it).name, load(it)) }
            val res = CocOcr.fullScanRows(rowProvider, frames, roster, PngEncoderJvm(), { name, text ->
                if (outDir != null) {
                    java.io.File(outDir, name.substringBeforeLast('.') + ".rows.json.txt")
                        .writeText(text, Charsets.UTF_8)
                }
            })
            println("TOKENS requests=" + meter.calls + " input=" + meter.inputTokens + " output=" + meter.outputTokens)
            for (d in res.frameDebug) println("% " + d)
            val joined = res.rows.joinToString("\n") { l -> l.joinToString(",") { CocOcr.csvField(it) } } + "\n"
            if (csvPath != null) java.io.File(csvPath).writeText(joined, Charsets.UTF_8)
            for (l in res.rows) println(l.joinToString(",") { CocOcr.csvField(it) })
        }
        else -> println("未知命令 " + cmd)
    }
}

/** 计费用量累加器：包一层 provider，统计请求次数与 token（费用估算用，不参与业务）。 */
class MeteredProvider(private val delegate: OcrProvider) : OcrProvider {
    override val id: String get() = delegate.id
    var calls = 0
    var inputTokens = 0
    var outputTokens = 0

    override fun recognize(png: ByteArray, name: String): OcrText = recognize(png, name, "")

    override fun recognize(png: ByteArray, name: String, prompt: String): OcrText {
        val r = delegate.recognize(png, name, prompt)
        calls++
        inputTokens += r.inputTokens
        outputTokens += r.outputTokens
        return r
    }
}

/** 单引擎：百炼 qwen3.5-ocr（PRD v3.12 移除了 DeepSeek 兜底，不再有第二把 Key）。 */
fun pickProvider(): OcrProvider {
    val dashscope = System.getenv("DASHSCOPE_API_KEY")
    if (dashscope.isNullOrBlank()) error("未找到 DASHSCOPE_API_KEY 环境变量")
    return QwenProvider(dashscope, transport = JvmTransport())
}

/** 按行切块的 qwen provider：提示词走 RowPrompts，task 不传（自由文本 JSON）。 */
fun pickRowProvider(): OcrProvider {
    val dashscope = System.getenv("DASHSCOPE_API_KEY")
    if (dashscope.isNullOrBlank()) error("rows 需要 DASHSCOPE_API_KEY")
    return QwenProvider(dashscope, transport = JvmTransport(), task = null, prompt = RowPrompts.WAR_ROW)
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

/** JVM PNG 编码：兼容 JvmImage 与 roster 模块的内存位图。 */
class PngEncoderJvm : cococr.PngEncoder {
    override fun encode(im: cococr.RgbImage): ByteArray {
        if (im is cococr.roster.BufferedRgbImage) {
            val buffered = java.awt.image.BufferedImage(
                im.width, im.height, java.awt.image.BufferedImage.TYPE_INT_ARGB,
            )
            buffered.setRGB(0, 0, im.width, im.height, im.pixelsRef(), 0, im.width)
            return png(buffered)
        }
        if (im is JvmImage) return im.toPngBytes()
        val buffered = java.awt.image.BufferedImage(im.width, im.height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until im.height) for (x in 0 until im.width) buffered.setRGB(x, y, im.pixel(x, y))
        return png(buffered)
    }

    private fun png(image: java.awt.image.BufferedImage): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        javax.imageio.ImageIO.write(image, "png", out)
        return out.toByteArray()
    }
}