package cococr

import java.util.concurrent.atomic.AtomicInteger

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
 * 端到端门面：多帧战争截图 -> 裁剪 -> OCR -> 解析 -> 校验 ->
 * 星对齐 -> 跨帧按 rank 字段级合并 -> 名单匹配 -> App CSV 行。
 *
 * 与 jvm CLI 的 runFull 行为一致；core 不依赖任何平台 API。
 */
object CocOcr {

    const val CSV_HEADER = "成员名,排名,总星数,进攻1摧毁率,进攻2摧毁率,进攻1对手序号,进攻2对手序号"

    fun fullScan(
        provider: OcrProvider,
        frames: List<WarFrame>,
        roster: List<String>,
        encodePng: PngEncoder,
        onOcrText: (frame: String, text: String) -> Unit = { _, _ -> },
    ): WarScanResult {
        val byRank = LinkedHashMap<Int, MutableList<OcrRow>>()
        val frameDebug = ArrayList<String>()
        for (f in frames) {
            val name = f.name
            val im = f.image
            val (box, _) = Geometry.cropRegion(im) ?: continue
            val crop = im.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            val r = provider.recognize(encodePng.encode(crop), name)
            onOcrText(name, r.text)
            val parsed = Parse.parseText(r.text)
            // 可疑行不再有兜底引擎重识别（PRD v3.12）：解析结果原样往下走，
            // 由导入预览让用户人工核对——预览本身就是确认环节。
            val rows = Pipeline.validate(parsed.rows, parsed.rows.size)
            val nMembers = rows.size
            frameDebug.add(name + " rows=" + nMembers +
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
     * 按行切块识别（推荐给战报截图）：每帧按**行分隔线**定位成员行（`RowLines`，行距取批次共识），
     * 逐行裁一条条带；单条带单请求、提示词直接要 JSON，避免整帧 OCR 的丢行与行错位。
     *
     * 被截断的行（条带越过图像/面板边界）在 [RowStrips] 就已剔除，不产生请求；
     * 字段缺失的行保留（由 RowJson 记缺失），解析后仍走跨帧按 rank 合并与名单匹配。
     * 总星数由行条带的模型 JSON 直接给出，不再有「按行序对齐本地数星结果」这一步。
     */
    fun fullScanRows(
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
        /**
         * 行条带请求的并发数。每条条带彼此独立，串行发就是在等网络；
         * 1 = 完全串行（旧行为，测试默认），App 传 [OcrBatch.MAX_CONCURRENCY] 以内的值。
         */
        concurrency: Int = 1,
    ): WarScanResult {
        val frameDebug = ArrayList<String>()
        val frameOrder = frames.mapIndexed { index, frame -> frame.name to index }.toMap()
        val candidates = ArrayList<WarRowDedupe.Candidate>()

        // 第一阶段只做本地裁剪与行指纹：不联网、不 OCR。
        // 先扫一遍所有帧的行分隔线，得到批次共识行距：列表顶部那一帧常被按钮条与
        // 「成员 50/50」分隔带干扰，自算行距会偏小，必须用共识值覆盖。
        val prepared = frames.mapNotNull { f ->
            val (box, info) = Geometry.cropRegion(f.image) ?: return@mapNotNull null
            val crop = f.image.crop(box[0], box[1], box[2] - 1, box[3] - 1)
            val panel = Geometry.panelBox(crop) ?: intArrayOf(0, 0, crop.width - 1, crop.height - 1)
            f to Triple(crop, info, RowLines.scan(crop, panel))
        }
        val consensusPitch = RowLines.consensusPitch(prepared.map { it.second.third })
        for ((frameIndex, f) in frames.withIndex()) {
            val name = f.name
            val preparedFrame = prepared.firstOrNull { it.first === f } ?: continue
            val (crop, info, _) = preparedFrame.second
            val rowCrop = RowStrips.cropRows(
                crop,
                intArrayOf(0, 0, crop.width - 1, crop.height - 1),
                info.rowCount,
                consensusPitch,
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
                    fingerprint = RowFingerprint.dHashFull(strip.image),
                    signature = RowFingerprint.signature(strip.image),
                    rankSignature = RowFingerprint.signature(strip.image, 0, 8),
                    bandSignature = RowFingerprint.bandSignature(strip.image),
                )
            }
            // 行数对账：区间总数 = 行数 + 剔除数，任何一个区间都必须有归属，
            // 不允许出现「分隔线之间有一行，但既没切出来也没记剔除」的情况。
            frameDebug.add(
                name + " detected=" + rowCrop.strips.size +
                    " skipped=" + rowCrop.skippedIncomplete +
                    " pitch=" + String.format(java.util.Locale.US, "%.1f", consensusPitch),
            )
        }

        // OCR 前的重叠行去重：滚动截屏相邻帧会重叠若干行（上一帧末尾 = 下一帧开头），
        // 那几行是**同一批像素**，没必要各花一次请求。
        //
        // 与旧实现（整批按像素去重）的区别：这里是 [RowOverlapDedupe] 的严格形态——只比相邻帧的
        // 「上一帧尾部 ↔ 下一帧头部」，重叠量最多 5 行，重叠区保留后一帧那份（裁切更完整），
        // 判不准就一行都不删。旧实现任意两行都可能被合并，「0 星 · 未使用」的行长得极像，
        // 真机上曾因此丢掉 rank 2/7/16 三条真实行（长图只剩 32 行）。
        // 空帧照样留在序列里：去重只在**物理相邻**的两帧之间比对，跨过空帧不算相邻。
        val candidatesByFrame = candidates.groupBy { it.frame }
        val dropped = RowOverlapDedupe.duplicates(
            frames = frames.map { f ->
                FrameRowSignatures(f.name, candidatesByFrame[f.name].orEmpty().map { it.bandSignature })
            },
            threshold = RowOverlapDedupe.DEFAULT_THRESHOLD,
        )
        val selected = if (dropped.isEmpty()) {
            candidates
        } else {
            candidates.filter { RowKey(it.frame, it.strip.index) !in dropped }
        }
        if (dropped.isNotEmpty()) frameDebug.add("重叠行去重：跳过 " + dropped.size + " 行")

        onRowProgress(0, 0)
        // 断点命中的行直接复用（上次失败前已经花过钱的），其余一次性交给并发批处理。
        // 批处理的元素是「在 selected 里的下标」：结果按提交顺序落回同一个下标，
        // 于是无论并发多少，合并/聚类看到的顺序都与串行版本一致。
        val texts = arrayOfNulls<String>(selected.size)
        val cacheKeys = selected.map { candidate ->
            candidate.frame + "#" + candidate.fingerprint.toString(16) +
                "#r" + candidate.strip.index + "#" + prompt.hashCode()
        }
        val pendingSlots = ArrayList<Int>()
        for ((slot, key) in cacheKeys.withIndex()) {
            val cached = checkpoint?.read(key)
            if (!cached.isNullOrBlank()) texts[slot] = cached else pendingSlots += slot
        }
        val total = selected.size
        val finished = AtomicInteger(total - pendingSlots.size)
        OcrBatch.recognizeAll(
            provider = provider,
            items = pendingSlots,
            png = { slot -> encodePng.encode(selected[slot].strip.image) },
            tag = { slot ->
                val candidate = selected[slot]
                candidate.frame + "#r" + (candidate.strip.index + 1)
            },
            prompt = prompt,
            concurrency = concurrency,
            onResult = { slot, text ->
                texts[slot] = text
                checkpoint?.write(cacheKeys[slot], text)
            },
            onComplete = { _, _ -> onRowProgress(finished.incrementAndGet(), total) },
        )

        // 识别后的观测：每帧每行的「条带像素 + 识别结果 + 条带本身」，供聚类去重。
        // 顺序仍是「帧序 + 条带序」，与串行版本完全一致。
        val observations = ArrayList<RowObservation>(selected.size)
        val slotsByFrame = LinkedHashMap<String, MutableList<Int>>()
        for ((slot, candidate) in selected.withIndex()) {
            slotsByFrame.getOrPut(candidate.frame) { mutableListOf() }.add(slot)
        }
        for ((name, slots) in slotsByFrame) {
            val nMembers = slots.size
            val frameTexts = ArrayList<String>(nMembers)
            slots.forEachIndexed { idx, slot ->
                val candidate = selected[slot]
                val text = texts[slot] ?: ""
                val row = RowJson.parse(text, candidate.strip.index + 1)
                row.interior = idx in 1 until nMembers - 1
                row.source = name
                row.sources.add(name)
                frameTexts += text
                observations += RowObservation(
                    frame = name,
                    frameOrder = candidate.frameOrder,
                    stripIndex = candidate.strip.index,
                    signature = candidate.signature,
                    row = row,
                    strip = candidate.strip.image,
                )
            }
            onOcrText(name, frameTexts.joinToString("\n"))
            // 星数不在这里对齐：总星数由行条带的模型 JSON 直接给出（[RowJson] 的 total），
            // 与行是同一个请求、同一张图，不会像「按行序对 CNN 结果」那样整段错位。
            frameDebug.add(
                name + " rows=" + nMembers + " strips=" + nMembers +
                    " skipped=0" +
                    " chars=" + frameTexts.sumOf { it.length },
            )
        }

        // 识别**之后**才去重：同一成员行在滚动重叠区会被识别两次，此时用「名字 + 名次」
        // 结构化字段聚类合并，判错的代价只是多一行（用户能在预览页看见），不会再丢真实成员。
        val clusters = RowCluster.group(observations)
        // 每个聚类就是一条成员行：组内字段投票，主行取最完整的那条。
        // 这里**不再按名次二次合并**——名次 OCR 读错时两条不同成员会撞名次，
        // 按名次合并就会把其中一条吃掉，正是要杜绝的丢行。
        // 名次重复留给 CSV 行序处理（PRD FR-1.6：行序即名次，导入时会按行序重排）。
        val preference = { row: OcrRow -> rowCompleteness(row) * 1000 + (frameOrder[row.source] ?: 0) }
        val picked = clusters.map { cluster ->
            val votes = cluster.map { it.row }
            // 选中的那条既是字段来源，也是溯源条带来源——两边必须同一条，
            // 否则长图上的图和库里那行对不上（组内字段投票可能来自别的候选）。
            val index = Pipeline.bestIndex(votes, preference)
            val row = if (votes.size == 1) votes.first() else Pipeline.mergeRank(votes, preference).row
            row to cluster[index]
        }
        val ordered = picked.sortedWith(
            compareBy({ if (it.first.rank > 0) it.first.rank else Int.MAX_VALUE }, { it.first.name }),
        )
        val merged = ordered.map { it.first }
        Pipeline.applyNameMatch(merged, roster)
        // 溯源长图只保留**去重后实际入库**的那些行，条带取自同一条观测。
        // 放在名单匹配之后：长图标注的名字要与最终 CSV 一致。
        val uploaded = ordered.map { (row, observation) ->
            TraceRow(observation.strip, row.rank, row.name, observation.frame)
        }
        if (merged.isEmpty()) return WarScanResult(emptyList(), emptyList(), frameDebug)
        // 行数不变量（PRD FR-7.7）：成员行数不得少于名次跨度。
        // 少于说明中间有行没被切出来或被误合并——这是「缺行」，必须整批失败让用户重来，
        // 绝不能带着缺行落库（真机曾因此把 35 行导成 34 行）。
        ensureNoMissingRows(merged, frameDebug)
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
    /**
     * 行数不变量（PRD FR-7.7）：成员行数不得少于「名次跨度」。
     *
     * 名次是「这一行在名单里排第几」，名次从 a 到 b 就意味着这一段里有 b-a+1 个成员；
     * 行数少于这个跨度，说明中间有行没被切出来、或被误合并——这是缺行，必须整批失败，
     * 不能带着缺行落库（真机曾因此把 35 行导成 34 行）。
     *
     * 用跨度而不是最大值，是因为一次识别可能只覆盖名单中段（截屏从第 20 名开始），
     * 此时要求「行数 ≥ 最大名次」会把正常结果判成缺行。
     */
    fun ensureNoMissingRows(merged: List<OcrRow>, frameDebug: List<String>) {
        if (merged.isEmpty()) return
        val ranked = merged.filter { it.rank > 0 }
        if (ranked.isEmpty()) return
        val span = ranked.maxOf { it.rank } - ranked.minOf { it.rank } + 1
        if (ranked.size < span) {
            // 帧明细是给开发看的诊断，不放进 message：界面上要显示的是「缺几行、补哪一屏」。
            throw MissingRowsException(
                foundRows = ranked.size,
                span = span,
                minRank = ranked.minOf { it.rank },
                maxRank = ranked.maxOf { it.rank },
                detail = frameDebug.joinToString(" | "),
            )
        }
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

    /**
     * 行数不变量不满足（识别缺行）。
     *
     * 单独一种异常类型：界面要按「缺几行、补哪一屏」给用户一句人话，
     * 而不是把 Java 异常原文和帧明细糊在页面上；明细留给 logcat。
     */
    class MissingRowsException(
        val foundRows: Int,
        val span: Int,
        val minRank: Int,
        val maxRank: Int,
        val detail: String,
    ) : IllegalStateException(
        "识别缺行：只得到 " + foundRows + " 行，但名次跨度是 " + span +
            "（名次 " + minRank + ".." + maxRank + "）；帧明细：" + detail,
    )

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