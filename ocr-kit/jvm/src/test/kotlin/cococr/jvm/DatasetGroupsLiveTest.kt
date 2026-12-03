package cococr.jvm

import cococr.CocOcr
import cococr.QwenProvider
import cococr.RowPrompts
import cococr.WarFrame
import java.io.File
import kotlin.test.Test

/** 真机素材回归：ocr-train 9 组整批识别，打印行数与名次跨度。需要 DASHSCOPE_API_KEY。 */
class DatasetGroupsLiveTest {

    @Test
    fun allGroups() {
        val key = System.getenv("DASHSCOPE_API_KEY")
        if (key.isNullOrBlank()) { println("DATASET skipped: no key"); return }
        val root = File(System.getenv("OCR_TEST_ROOT") ?: "E:/projects/ocr-train/dataset/war")
        val provider = QwenProvider(key, transport = JvmTransport(), task = null, prompt = RowPrompts.WAR_ROW)
        val log = StringBuilder()
        for (dir in root.listFiles { f -> f.isDirectory }!!.sortedBy { it.name }) {
            val frames = dir.listFiles { f -> f.name.endsWith(".png") }!!.sortedBy { it.name }
                .map { WarFrame(it.name, JvmImage.load(it.absolutePath)) }
            val started = System.currentTimeMillis()
            val outcome = runCatching {
                CocOcr.fullScanRows(provider, frames, emptyList(), PngEncoderJvm(), concurrency = 12)
            }
            log.append("DATASET " + dir.name + " frames=" + frames.size + " ms=" + (System.currentTimeMillis() - started) + "\n")
            outcome.fold(
                onSuccess = { r ->
                    val ranks = r.merged.map { it.rank }.filter { it > 0 }
                    val span = if (ranks.isEmpty()) 0 else ranks.max() - ranks.min() + 1
                    val dupRanks = ranks.groupingBy { it }.eachCount().filter { it.value > 1 }
                    log.append("  OK rows=" + r.merged.size + " rank=" + (ranks.minOrNull() ?: 0) +
                        ".." + (ranks.maxOrNull() ?: 0) + " span=" + span + " dupRanks=" + dupRanks + "\n")
                },
                onFailure = { e -> log.append("  FAIL " + (e.message ?: "") + "\n") },
            )
        }
        File("build/tmp/dataset-run.log").writeText(log.toString(), Charsets.UTF_8)
        println(log)
    }
}
