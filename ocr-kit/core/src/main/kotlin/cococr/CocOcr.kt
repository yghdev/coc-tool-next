package cococr

/**
 * 一帧待识别的战争截图。name 用于日志/缓存键，image 为原始截图。
 */
class WarFrame(val name: String, val image: RgbImage)

/** PNG 编码器由平台层提供：JVM=JvmImage.toPngBytes；Android=Bitmap.compress。 */
fun interface PngEncoder {
    fun encode(im: RgbImage): ByteArray
}

class WarScanResult(
    /** CSV 数据行（不含表头）：成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号 */
    val rows: List<List<String>>,
    /** 结构化合并结果，App 可直接取字段。 */
    val merged: List<OcrRow>,
    /** 每帧诊断（帧名 rows=N stars=[..] finish=..）。 */
    val frameDebug: List<String>,
)

/**
 * 端到端门面：多帧战争截图 -> 裁剪 -> CNN 数星 -> OCR -> 解析 -> 校验 ->
 * 星对齐 -> 跨帧按 rank 字段级合并 -> 名单匹配 -> App CSV 行。
 *
 * 与 jvm CLI 的 runFull 行为一致；core 不依赖任何平台 API。
 */
object CocOcr {

    const val CSV_HEADER = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"

    fun fullScan(
        cnn: StarCnn,
        provider: OcrProvider,
        frames: List<WarFrame>,
        roster: List<String>,
        encodePng: PngEncoder,
        onOcrText: (frame: String, text: String) -> Unit = { _, _ -> },
        /** 可选兜底引擎：出现 MISSING_ 或 NAME_ 开头可疑行时，对同一裁剪图整帧重识别一次。 */
        fallbackProvider: OcrProvider? = null,
        onFallbackText: (frame: String, text: String) -> Unit = { _, _ -> },
    ): WarScanResult {
        val byRank = LinkedHashMap<Int, MutableList<OcrRow>>()
        val frameDebug = ArrayList<String>()
        for (f in frames) {
            val name = f.name
            val im = f.image
            val (box, _) = Geometry.cropRegion(im) ?: continue
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            val stars = Stars.detectStars(cnn, crop)
            val r = provider.recognize(encodePng.encode(crop), name)
            onOcrText(name, r.text)
            val parsed = Parse.parseText(r.text)
            val rows = Pipeline.validate(parsed.rows, parsed.rows.size)
            if (fallbackProvider != null && rows.any { Pipeline.isSuspect(it) }) {
                try {
                    val r2 = fallbackProvider.recognize(encodePng.encode(crop), name)
                    onFallbackText(name, r2.text)
                    val fb = Parse.parseText(r2.text)
                    val fbRows = Pipeline.validate(fb.rows, fb.rows.size)
                    val fbByRank = fbRows.associateBy { it.rank }
                    for (row in rows) {
                        if (!Pipeline.isSuspect(row)) continue
                        val f = fbByRank[row.rank]
                        if (f != null) Pipeline.applyFallback(row, f, name)
                    }
                } catch (e: Exception) {
                    frameDebug.add(name + " fallback 失败: " + (e.message ?: e.toString()))
                }
            }
            Pipeline.alignStars(rows, stars?.first ?: emptyList(), name)
            val nMembers = rows.size
            frameDebug.add(name + " rows=" + nMembers + " stars=" + (stars?.first ?: "[]") +
                " finish=" + r.finishReason + " chars=" + r.text.length)
            for ((idx, row) in rows.withIndex()) {
                row.interior = idx in 1 until nMembers - 1
                row.source = name
                row.sources.add(name)
                byRank.getOrPut(row.rank) { mutableListOf() }.add(row)
            }
        }
        val merged = mutableListOf<OcrRow>()
        for (rank in byRank.keys.sorted()) merged.add(Pipeline.mergeRank(byRank[rank]!!).row)
        Pipeline.applyNameMatch(merged, roster)
        val n = merged.maxOfOrNull { it.rank } ?: return WarScanResult(emptyList(), emptyList(), frameDebug)
        val out = ArrayList<List<String>>()
        for (rank in 1..n) {
            val row = merged.firstOrNull { it.rank == rank }
            if (row == null) {
                out.add(listOf("", rank.toString(), "-1", "-1", "-1", "", ""))
            } else {
                out.add(listOf(
                    row.name,
                    rank.toString(),
                    row.stars.toString(),
                    (row.a1p ?: -1).toString(),
                    (row.a2p ?: -1).toString(),
                    csvTarget(row.a1t, row.a1p, row.a1u),
                    csvTarget(row.a2t, row.a2p, row.a2u),
                ))
            }
        }
        return WarScanResult(out, merged, frameDebug)
    }

    /** App/真值约定：未使用（u=true）→ 0；missing（p=null）→ 空；有目标 → 原值。 */
    fun csvTarget(t: String, p: Int?, unused: Boolean): String = when {
        unused -> "0"
        p == null -> ""
        else -> t
    }

    /** RFC4180 字段转义。 */
    fun csvField(s: String): String =
        if (s.contains(',') || s.contains('"')) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
