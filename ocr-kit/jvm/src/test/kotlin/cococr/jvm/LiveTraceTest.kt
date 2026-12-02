package cococr.jvm

import cococr.CocOcr
import cococr.QwenProvider
import cococr.RowPrompts
import cococr.TraceMontage
import cococr.WarFrame
import cococr.roster.RosterFrame
import cococr.roster.RosterOcrGateway
import cococr.roster.RosterOcrRequest
import cococr.roster.RosterOcrResponse
import cococr.roster.RosterPipeline
import cococr.roster.RosterPipelineRunner
import cococr.roster.RosterPrompts
import cococr.roster.safeId
import java.io.File
import kotlin.test.Test

/** 真机联调：用真实截图跑一次完整识别，把溯源长图写到 build/live-trace 供人工审阅。 */
class LiveTraceTest {

    private val out = File("E:/projects/coc-tool-next/build/live-trace").apply { mkdirs() }

    private fun key(): String {
        val env = System.getenv("qwen-api-key") ?: System.getenv("QWEN_API_KEY")
        if (!env.isNullOrBlank()) return env.trim()
        val file = File("E:/projects/coc-tool-next/build/dbg/live/key.txt")
        return file.readText().trim()
    }

    private fun frames(dir: String, prefix: String): List<File> =
        File(dir).listFiles { f -> f.name.startsWith(prefix) }!!.sortedBy { it.name }

    /** 默认跳过：这是手动联调用例，会真实调用付费接口，不能进 CI。 */
    private fun requireOptIn() {
        org.junit.Assume.assumeTrue("设置 LIVE_OCR=1 才跑真实识别", System.getenv("LIVE_OCR") == "1")
    }

    @Test
    fun warTrace() {
        requireOptIn()
        val dir = "E:/projects/OCR/real_shots"
        val files = frames(dir, "shot_")
        println("LIVE war frames=" + files.size)
        val provider = QwenProvider(key(), transport = JvmTransport(), task = null, prompt = RowPrompts.WAR_ROW)
        val cache = File(out, "war-cache").apply { mkdirs() }
        val res = CocOcr.fullScanRows(
                provider = provider,
            frames = files.map { WarFrame(it.name, JvmImage.load(it.absolutePath)) },
            roster = emptyList(),
            encodePng = PngEncoderJvm(),
            onOcrText = { name, text -> File(cache, safeId(name) + ".txt").writeText(text, Charsets.UTF_8) },
            onRowProgress = { done, total -> if (done % 10 == 0) println("LIVE war " + done + "/" + total) },
        )
        for (d in res.frameDebug) println("LIVE % " + d)
        println("LIVE war rows=" + res.rows.size + " trace=" + res.uploadedRows.size)
        for (r in res.rows) println("LIVE CSV " + r.joinToString(","))
        res.uploadedRows.forEach { println("LIVE TRACE " + it.rank + " | " + it.name + " | " + it.source) }
        val montage = TraceMontage.compose(res.uploadedRows.map { it.image })
        if (montage != null) {
            File(out, "war-trace.png").writeBytes(PngEncoderJvm().encode(montage))
            println("LIVE war trace -> " + File(out, "war-trace.png").absolutePath + " " + montage.width + "x" + montage.height)
        }
    }

    @Test
    fun rosterTrace() {
        requireOptIn()
        val dir = "E:/projects/OCR/r1"
        val fallback = "src/test/fixtures/roster"
        val base = if (File(dir).isDirectory) File(dir) else File(fallback)
        val files = frames(base.path, "shot_")
        println("LIVE roster frames=" + files.size + " dir=" + base.path)
        val prepared = RosterPipelineRunner.prepare(
            files.map { RosterFrame(it.name, JvmImage.load(it.absolutePath)) },
            RosterPipeline.NAME_CELL,
        )
        println("LIVE roster requests=" + prepared.requests.size)
        prepared.frameDebug.forEach { println("LIVE % " + it) }
        val provider = QwenProvider(key(), transport = JvmTransport(), task = null, prompt = RosterPrompts.CELL)
        val cache = File(out, "roster-cache").apply { mkdirs() }
        val gateway = object : RosterOcrGateway {
            var done = 0
            override fun recognize(request: RosterOcrRequest, png: ByteArray): RosterOcrResponse {
                val cached = File(cache, safeId(request.id) + ".txt")
                if (cached.isFile) return RosterOcrResponse(cached.readText(), provider.id)
                val text = provider.recognize(png, request.id, RosterPrompts.CELL).text
                cached.writeText(text, Charsets.UTF_8)
                done++
                if (done % 10 == 0) println("LIVE roster " + done)
                return RosterOcrResponse(text, provider.id)
            }
        }
        val result = RosterPipelineRunner.runPrepared(prepared, gateway, PngEncoderJvm())
        println("LIVE roster rows=" + result.rows.size + " trace=" + result.uploadedRows.size)
        result.rows.forEach { println("LIVE ROSTER " + it.rank + " | " + it.name + " | " + it.role + " | " + it.traceSource) }
        val montage = TraceMontage.compose(result.uploadedRows.map { it.image })
        if (montage != null) {
            File(out, "roster-trace.png").writeBytes(PngEncoderJvm().encode(montage))
            println("LIVE roster trace -> " + File(out, "roster-trace.png").absolutePath + " " + montage.width + "x" + montage.height)
        }
    }
}
