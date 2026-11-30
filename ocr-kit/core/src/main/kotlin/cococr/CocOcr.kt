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
    /**
     * 实际上传的行条带，按名次升序（名次缺失的排最后）。
     *
     * 供上传行溯源长图使用：这里就是「当初真正发给 OCR 的那些行」，
     * 事后想核对某一行数据对不对，翻这张图即可，不必重算。
     */
    val uploadedRows: List<TraceRow> = emptyList(),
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

    /**
     * 按行切块识别（推荐给战报截图）：每帧按金色总星徽章定位成员行，逐行裁 1536×130 条带，
     * 单条带单请求、提示词直接要 JSON，避免整帧 OCR 的丢行与行错位。
     *
     * 被截断的行（条带越过图像/面板边界）在 [RowStrips] 就已剔除，不产生请求；
     * 字段缺失的行保留（由 RowJson 记缺失），解析后仍走既有星数对齐、跨帧按 rank 合并与名单匹配。
     */
    fun fullScanRows(
        cnn: StarCnn,
        provider: OcrProvider,
        frames: List<WarFrame>,
        roster: List<String>,
        encodePng: PngEncoder,
        onOcrText: (frame: String, text: String) -> Unit = { _, _ -> },
        prompt: String = RowPrompts.WAR_ROW,
        checkpoint: WarOcrCheckpoint? = null,
        rankProvider: OcrProvider? = null,
        rankPrompt: String = RowPrompts.WAR_RANK,
        onRowProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): WarScanResult {
        val byRank = LinkedHashMap<Int, MutableList<OcrRow>>()
        val frameDebug = ArrayList<String>()
        val frameOrder = frames.mapIndexed { index, frame -> frame.name to index }.toMap()
        val candidates = ArrayList<WarRowDedupe.Candidate>()

        // 第一阶段只做本地裁剪与行指纹：不联网、不 OCR。
        for ((frameIndex, f) in frames.withIndex()) {
            val name = f.name
            val im = f.image
            val (box, info) = Geometry.cropRegion(im) ?: continue
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            val stars = Stars.detectStars(cnn, crop)
            val rowCrop = RowStrips.cropRows(
                crop,
                intArrayOf(0, 0, crop.width - 1, crop.height - 1),
                info.rowCount,
            )
            if (rowCrop.strips.isEmpty()) {
                frameDebug.add(name + " rows=0 strips=0 skipped=" + rowCrop.skippedIncomplete)
                continue
            }
            rowCrop.strips.forEach { strip ->
                candidates += WarRowDedupe.Candidate(
                    frame = name,
                    frameOrder = frameIndex,
                    strip = strip,
                    star = stars?.first?.getOrNull(strip.index),
                    fingerprint = RowFingerprint.dHashFull(strip.image),
                    signature = RowFingerprint.signature(strip.image),
                    rankSignature = RowFingerprint.signature(strip.image, 0, 8),
                )
            }
            frameDebug.add(
                name + " detected=" + rowCrop.strips.size +
                    " skipped=" + rowCrop.skippedIncomplete,
            )
        }

        // OCR 前**不做去重**：裁剪阶段只保证「每条条带都是一整行」（截断行已在 RowStrips 剔除），
        // 剩余完整行全部上传，把「是不是同一行」交给识别后的结构化聚类判断。
        // 识别前去重只能靠像素，而「0 星 · 未使用」的行长得极像，按像素删会把不同成员合成一行
        // （真机曾因此丢掉 rank 2/7/16 三条真实行，长图只剩 32 行）。
        val selected = candidates
        onRowProgress(0, 0)
        val seenRanks = LinkedHashSet<Int>()
        // 识别后的观测：每帧每行的「条带像素 + 识别结果 + 条带本身」，供聚类去重。
        val observations = ArrayList<RowObservation>(selected.size)
        val selectedByFrame = selected.groupBy { it.frame }
        for ((frameIndex, f) in frames.withIndex()) {
            val name = f.name
            val chosen = selectedByFrame[name].orEmpty()
            if (chosen.isEmpty()) continue
            val rows = ArrayList<OcrRow>(chosen.size)
            val texts = ArrayList<String>(chosen.size)
            for (candidate in chosen) {
                val strip = candidate.strip
                val tag = name + "#r" + (strip.index + 1)
                val cacheKey = name + "#" + candidate.fingerprint.toString(16) + "#r" + strip.index + "#" + prompt.hashCode()
                val cached = checkpoint?.read(cacheKey)
                val text = if (!cached.isNullOrBlank()) {
                    cached
                } else {
                    val r = provider.recognize(encodePng.encode(strip.image), tag, prompt)
                    checkpoint?.write(cacheKey, r.text)
                    r.text
                }
                val row = RowJson.parse(text, strip.index + 1)
                observations += RowObservation(
                    frame = name,
                    frameOrder = frameIndex,
                    stripIndex = strip.index,
                    signature = candidate.signature,
                    row = row,
                    strip = strip.image,
                )
                seenRanks += row.rank
                onRowProgress(seenRanks.size, seenRanks.maxOrNull() ?: 0)
                texts.add(text)
                rows.add(row)
            }
            onOcrText(name, texts.joinToString("\n"))
            val starsPerRow = chosen.mapNotNull { it.star }
            Pipeline.alignStars(rows, starsPerRow, name)
            val nMembers = rows.size
            frameDebug.add(
                name + " rows=" + nMembers + " strips=" + chosen.size +
                    " skipped=0" +
                    " stars=" + starsPerRow + " chars=" + texts.sumOf { it.length },
            )
            for ((idx, row) in rows.withIndex()) {
                row.interior = idx in 1 until nMembers - 1
                row.source = name
                row.sources.add(name)
            }
        }

        // 识别**之后**才去重：同一成员行在滚动重叠区会被识别两次，此时用「名字 + 名次」
        // 结构化字段聚类合并，判错的代价只是多一行（用户能在预览页看见），不会再丢真实成员。
        val clusters = RowCluster.group(observations)
        // 溯源长图按**成员行**出图：每组取一条最有代表性的条带，长图行数与最终 CSV 行数对得上。
        val uploaded = clusters.map { cluster ->
            val representative = cluster.first()
            TraceRow(
                representative.strip,
                representative.row.rank,
                representative.row.name,
                representative.frame,
            )
        }.toMutableList()
        // 每个聚类就是一条成员行：组内字段投票，主行取最完整的那条。
        // 这里**不再按名次二次合并**——名次 OCR 读错时两条不同成员会撞名次，
        // 按名次合并就会把其中一条吃掉，正是要杜绝的丢行。
        // 名次重复留给 CSV 行序处理（PRD FR-1.6：行序即名次，导入时会按行序重排）。
        val merged = clusters.map { cluster ->
            val votes = cluster.map { it.row }
            if (votes.size == 1) {
                votes.first()
            } else {
                Pipeline.mergeRank(votes) { row ->
                    rowCompleteness(row) * 1000 + (frameOrder[row.source] ?: 0)
                }.row
            }
        }.sortedWith(compareBy({ if (it.rank > 0) it.rank else Int.MAX_VALUE }, { it.name }))
        Pipeline.applyNameMatch(merged, roster)
        if (merged.isEmpty()) return WarScanResult(emptyList(), emptyList(), frameDebug)
        // 直接遍历 merged 输出，不按名次查表：名次可能重复（名次 OCR 读错、或同一名次上真有
        // 两条不同成员），按 1..n 查表会把重复名次里的另一条吃掉，造成「长图 36 行、CSV 35 行」。
        val out = ArrayList<List<String>>()
        for (row in merged) {
            out.add(listOf(
                row.name,
                row.rank.toString(),
                row.stars.toString(),
                (row.a1p ?: -1).toString(),
                (row.a2p ?: -1).toString(),
                csvTarget(row.a1t, row.a1p, row.a1u),
                csvTarget(row.a2t, row.a2p, row.a2u),
            ))
        }
        return WarScanResult(
            rows = out,
            merged = merged,
            frameDebug = frameDebug,
            // 名次缺失（<=0）的排最后，其余按名次升序——与长图从上往下看的一致。
            uploadedRows = uploaded.sortedWith(compareBy { if (it.rank > 0) it.rank else Int.MAX_VALUE }),
        )
    }
    private fun rowCompleteness(row: OcrRow): Int {
        var score = 0
        if (row.name.isNotBlank()) score++
        if (row.a1p != null) score++
        if (row.a1t.isNotEmpty()) score++
        if (row.a2p != null) score++
        if (row.a2t.isNotEmpty()) score++
        if (row.a1u || row.a2u) score++
        return score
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