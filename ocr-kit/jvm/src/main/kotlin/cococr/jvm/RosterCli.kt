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

    if (textDir == null) {
        println("联网 OCR 未接入（占位）：仅完成离线裁剪/拼接，未发送任何网络请求。")
        println("用 --text-dir <目录> 提供离线 OCR 文本（文件名 = <请求 id>.txt），即可跑通解析/合并/报告。")
        return 0
    }

    val baseGateway: RosterOcrGateway = DirectoryRosterOcrGateway(File(textDir))
    val gateway: RosterOcrGateway = if (cacheDir != null) {
        CachingRosterOcrGateway(baseGateway, File(cacheDir))
    } else {
        baseGateway
    }
    val result = RosterPipelineRunner.runPrepared(prepared, gateway, encoder)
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

private const val ROSTER_USAGE =
    "用法: ocr-kit roster --pipeline a|b|c --out <dir> [--truth <csv>] [--text-dir <dir>] [--montage <png>] [--scale 2] [--columns 6] <图片...>"