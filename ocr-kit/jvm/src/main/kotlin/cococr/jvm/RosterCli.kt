package cococr.jvm

import cococr.CocOcr
import cococr.roster.CachingRosterOcrGateway
import cococr.roster.DirectoryRosterOcrGateway
import cococr.roster.RosterFrame
import cococr.roster.RosterOcrGateway
import cococr.roster.RosterPipeline
import cococr.roster.RosterPipelineRunner
import cococr.roster.RosterReport
import cococr.roster.safeId
import java.io.File

/**
 * 花名册 OCR 的离线调试入口（联网 OCR 留了 [RosterOcrGateway] 接缝）。
 *
 * 用法：
 *   ocr-kit roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>]
 *                  [--montage <png>] [--scale 2] [--columns 6] <图片...>
 *
 * 不传 --text-dir：只做裁剪/拼接，输出 requests/ 与 montage.png，并提示联网 OCR 未接入。
 * 传 --text-dir：读取 <请求 id>.txt 作为 OCR 文本，跑通解析/合并/真值对比/报告。
 */
fun runRoster(args: List<String>): Int {
    var pipeline = RosterPipeline.NAME_SHEET
    var truth: String? = null
    var outDir = "build/roster-out"
    var textDir: String? = null
    var montagePath: String? = null
    var scale = 2
    var columns = 6
    var cacheDir: String? = null
    var live = false
    val images = ArrayList<String>()
    var i = 0
    while (i < args.size) {
        when (args[i]) {
            "--pipeline" -> pipeline = when (args[++i].lowercase()) {
                "a" -> RosterPipeline.FULL_PANEL
                "b" -> RosterPipeline.NAME_CELL
                "c" -> RosterPipeline.NAME_SHEET
                else -> { println("未知流水线：" + args[i]); return 2 }
            }
            "--truth" -> truth = args[++i]
            "--out" -> outDir = args[++i]
            "--text-dir" -> textDir = args[++i]
            "--montage" -> montagePath = args[++i]
            "--scale" -> scale = args[++i].toInt()
            "--columns" -> columns = args[++i].toInt()
            "--cache" -> cacheDir = args[++i]
            "--live" -> live = true
            else -> images += args[i]
        }
        i++
    }
    if (images.isEmpty()) { println(ROSTER_USAGE); return 2 }

    val frames = images.map { RosterFrame(File(it).name, JvmImage.load(it)) }
    frames.firstOrNull()?.let { first ->
        val panel = cococr.roster.RosterGeometry.panel(first.image)
        val rows = panel?.let { cococr.roster.RosterGeometry.rows(first.image, it) }
        println("panel=" + panel + " rows=" + (rows?.size ?: -1))
    }
    val prepared = RosterPipelineRunner.prepare(frames, pipeline, scale, columns)
    if (prepared.requests.isEmpty()) {
        println("没有可处理的截图（未找到面板或图片为空）")
        return 1
    }
    if (System.getenv("ROSTER_DEBUG_ROWS") != null) {
        for (frame in frames) {
            val panel = cococr.roster.RosterGeometry.panel(frame.image) ?: continue
            val rows = cococr.roster.RosterGeometry.rows(frame.image, panel)
            println("ROWS " + frame.name + " panel=" + panel + " rows=" + rows.size + " " +
                rows.map { it.top.toString() + ".." + it.bottom })
        }
    }
    if (System.getenv("ROSTER_DEBUG_DEDUPE") != null) {
        prepared.frameDebug.forEach { println("DEBUG " + it) }
    }
    val out = File(outDir).apply { mkdirs() }
    val requestDir = File(out, "requests").apply { mkdirs() }
    val encoder = PngEncoderJvm()
    for (request in prepared.requests) {
        File(requestDir, safeId(request.id) + ".png").writeBytes(encoder.encode(request.image))
    }
    prepared.montage?.let { montage ->
        File(montagePath ?: File(out, "montage.png").path).writeBytes(encoder.encode(montage))
    }
    println("裁剪完成：" + prepared.requests.size + " 个请求 → " + requestDir.path)

    if (textDir == null && !live) {
        println("未指定 OCR 来源：仅完成离线裁剪/拼接，未发送任何网络请求。")
        println("用 --text-dir <目录> 提供离线 OCR 文本，或 --live 直接调 qwen 跑通解析/合并/报告。")
        return 0
    }

    val liveGateway = if (live) LiveRosterGateway() else null
    val baseGateway: RosterOcrGateway = liveGateway
        ?: DirectoryRosterOcrGateway(File(requireNotNull(textDir)))
    val gateway: RosterOcrGateway = if (cacheDir != null) {
        CachingRosterOcrGateway(baseGateway, File(cacheDir))
    } else {
        baseGateway
    }
    // 与 App 的 RosterOcrEngine 一致：先花一次小请求读名次 montage，再只对去重后的行做名字 OCR。
    // 费用估算必须包含这一次请求，否则会比真机少算。
    val effective = liveGateway?.let { g ->
        val deduped = runCatching {
            val montage = cococr.roster.RosterRankDedupe.montage(prepared.requests) ?: return@runCatching null
            val rankText = g.recognizeRank(montage)
            cococr.roster.RosterRankDedupe.select(
                prepared.requests,
                cococr.roster.RosterRankDedupe.parse(rankText, prepared.requests.size),
            )
        }.getOrNull()
        if (deduped?.applied == true) prepared.copy(requests = deduped.requests) else prepared
    } ?: prepared
    val result = RosterPipelineRunner.runPrepared(effective, gateway, encoder)
    liveGateway?.let { g ->
        println("TOKENS requests=" + g.calls + " input=" + g.inputTokens + " output=" + g.outputTokens)
    }
    val csv = buildString {
        appendLine("名字,职位")
        result.rows.forEach { appendLine(CocOcr.csvField(it.name) + "," + it.role) }
    }
    File(out, "out.csv").writeText(csv, Charsets.UTF_8)

    val comparison = truth?.let { RosterReport.compare(result.rows, RosterReport.loadTruth(it)) }
    val markdown = RosterReport.toMarkdown(
        title = "花名册 OCR 离线报告",
        pipeline = pipeline,
        result = result,
        comparison = comparison,
        extra = mapOf(
            "OCR 网关" to "directory",
            "usage" to (result.usage ?: "-"),
            "输出目录" to out.path,
        ),
    )
    File(out, "report.md").writeText(markdown, Charsets.UTF_8)
    println("完成：" + result.rows.size + " 行，请求 " + result.requestCount + " 次 → " + File(out, "report.md").path)
    comparison?.let {
        println("名字 strict " + it.nameStrict + "/" + it.truthCount + "，职位 " + it.roleOk + "/" + it.truthCount)
    }
    return 0
}

/** 联网网关：每条请求一次 qwen（提示词见 [cococr.roster.RosterPrompts.CELL]）。 */
private class LiveRosterGateway : RosterOcrGateway {
    private val provider = pickRosterProvider()

    /** 调试用：ROSTER_LIVE_DUMP=<目录> 时把每条 OCR 原文落盘，便于核对判重。 */
    private val dumpDir = System.getenv("ROSTER_LIVE_DUMP")?.let { File(it).apply { mkdirs() } }

    var calls = 0
    var inputTokens = 0
    var outputTokens = 0

    /** 名次 montage 请求（与 App 同一条路径，走 RANK 提示词）。 */
    fun recognizeRank(image: cococr.RgbImage): String {
        val r = provider.recognize(PngEncoderJvm().encode(image), "rank", cococr.roster.RosterPrompts.RANK)
        calls++
        inputTokens += r.inputTokens
        outputTokens += r.outputTokens
        return r.text
    }

    override fun recognize(request: cococr.roster.RosterOcrRequest, png: ByteArray): cococr.roster.RosterOcrResponse {
        val r = provider.recognize(png, request.id, cococr.roster.RosterPrompts.CELL)
        calls++
        inputTokens += r.inputTokens
        outputTokens += r.outputTokens
        dumpDir?.let { File(it, safeId(request.id) + ".txt").writeText(r.text, Charsets.UTF_8) }
        return cococr.roster.RosterOcrResponse(r.text, provider = provider.id)
    }
}

private fun pickRosterProvider(): cococr.OcrProvider {
    val key = System.getenv("DASHSCOPE_API_KEY")
    if (key.isNullOrBlank()) error("--live 需要 DASHSCOPE_API_KEY")
    return cococr.QwenProvider(key, transport = JvmTransport(), task = null, prompt = cococr.roster.RosterPrompts.CELL)
}

private const val ROSTER_USAGE =
    "用法: ocr-kit roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir> | --live] " +
        "[--montage <png>] [--scale 2] [--columns 6] <图片...>\n" +
        "  --live  直接调 qwen（需 DASHSCOPE_API_KEY）；ROSTER_LIVE_DUMP=<目录> 可把每条 OCR 原文落盘"