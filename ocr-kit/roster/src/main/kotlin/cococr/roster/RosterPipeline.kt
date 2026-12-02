package cococr.roster

import cococr.FrameRowSignatures
import cococr.PngEncoder
import cococr.RowFingerprint
import cococr.RowKey
import cococr.RowOverlapDedupe
import cococr.RgbImage
import cococr.TraceRow

/**
 * 三条流水线的「准备」与「执行」。
 *
 * 准备阶段只做本地裁剪/拼接（离线、可单测）；执行阶段把每张请求图交给
 * [RosterOcrGateway]，再解析、跨帧合并。联网与否完全由网关决定。
 */
object RosterPipelineRunner {

    /** 一帧至少 3 个完整名次徽章才按花名册裁剪；不足不补模板。 */
    private const val MIN_ROWS_PER_FRAME = 3

    data class Prepared(
        val requests: List<RosterOcrRequest>,
        val frameDebug: MutableList<String> = mutableListOf(),
        val montage: BufferedRgbImage? = null,
    )

    fun prepare(
        frames: List<RosterFrame>,
        pipeline: RosterPipeline,
        scale: Int = 2,
        columns: Int = 6,
    ): Prepared = when (pipeline) {
        RosterPipeline.FULL_PANEL -> prepareFullPanel(frames)
        RosterPipeline.NAME_CELL -> prepareNameCells(frames)
        RosterPipeline.NAME_SHEET -> prepareNameSheet(frames, scale, columns)
    }

    private fun prepareFullPanel(frames: List<RosterFrame>): Prepared {
        val debug = mutableListOf<String>()
        val template = templateRows(frames, debug) ?: return Prepared(emptyList(), debug)
        val requests = frames.map { frame ->
            val panel = RosterGeometry.panel(frame.image) ?: template.first
            RosterOcrRequest(
                frame.name,
                RosterRequestKind.FULL_PANEL,
                RosterGeometry.listCrop(frame.image, panel, template.second),
            )
        }
        return Prepared(requests, debug)
    }

    /**
     * 行模板：同一批截图来自同一台设备、同一页面，行高与行位置固定。
     * 用第一帧（或第一个能识别到 ≥4 行的帧）校准一次，整批复用，避免逐帧检测抖动。
     */
    private fun templateRows(
        frames: List<RosterFrame>,
        debug: MutableList<String>,
    ): Pair<RosterGeometry.Panel, List<RosterGeometry.Row>>? {
        val pitch = RosterGeometry.consensusPitch(frames.map { it.image })
        for (frame in frames) {
            val panel = RosterGeometry.panel(frame.image) ?: continue
            val rows = RosterGeometry.rows(frame.image, panel, pitch)
            if (rows.size >= 4) return panel to rows
        }
        val panel = frames.firstOrNull()?.let { RosterGeometry.panel(it.image) } ?: return null
        debug += "未找到稳定绿色名次徽章，按 6 行兜底"
        return panel to RosterGeometry.fallbackRows(panel)
    }

    private fun prepareNameCells(frames: List<RosterFrame>): Prepared {
        val debug = mutableListOf<String>()
        var skippedFrames = 0
        // 先把每帧的行与行条带收齐：跨帧重叠去重要在所有帧之间比对，不能逐帧做。
        val perFrame = ArrayList<Triple<RosterFrame, RosterGeometry.Panel, List<Pair<RosterGeometry.Row, RgbImage>>>>()
        // 整批共用共识行距：列表顶部那帧的自算行距会被按钮条与「成员 50/50」分隔带带偏。
        val pitch = RosterGeometry.consensusPitch(frames.map { it.image })
        for (frame in frames) {
            val panel = RosterGeometry.panel(frame.image)
            if (panel == null) {
                skippedFrames++
                debug += frame.name + ": 未找到花名册面板，跳过"
                continue
            }
            val rows = RosterGeometry.rows(frame.image, panel, pitch)
            // 只认真正检测到名次徽章的行；介绍页/其它界面没有稳定行网格，直接跳过。
            // 行数按本帧实际检测结果，不再用「6 行模板」补齐。
            if (rows.size < MIN_ROWS_PER_FRAME || RosterGeometry.isFallbackRows(panel, rows)) {
                skippedFrames++
                val fallback = RosterGeometry.isFallbackRows(panel, rows)
                debug += "${frame.name}: 只检测到 ${rows.size} 行" +
                    (if (fallback) "（均分兜底）" else "") + "，跳过（不补模板）"
                continue
            }
            val rowsWithStrips = rows.map { row -> row to RosterGeometry.rowStrip(frame.image, panel, row) }
            perFrame += Triple(frame, panel, rowsWithStrips)
        }

        // 相邻帧重叠的行只留先出现的那份，避免同一成员被上传两次。
        val dropped = RowOverlapDedupe.duplicates(
            frames = perFrame.map { (frame, _, rowsWithStrips) ->
                FrameRowSignatures(
                    frame = frame.name,
                    rows = rowsWithStrips.map { RowFingerprint.bandSignature(it.second) },
                )
            },
            threshold = RowOverlapDedupe.DEFAULT_THRESHOLD,
        )
        if (dropped.isNotEmpty()) debug += "重叠行去重：丢弃 " + dropped.size + " 行"

        val requests = ArrayList<RosterOcrRequest>()
        for ((frame, panel, rowsWithStrips) in perFrame) {
            rowsWithStrips.forEachIndexed { index, (row, strip) ->
                if (RowKey(frame.name, index) in dropped) return@forEachIndexed
                requests += RosterOcrRequest(
                    id = frame.name + "#" + index,
                    kind = RosterRequestKind.NAME_CELL,
                    image = strip,
                    identityImage = RosterGeometry.identityStrip(frame.image, panel, row),
                    rankImage = RosterGeometry.rankStrip(frame.image, panel, row),
                )
            }
        }
        if (skippedFrames > 0) {
            debug += "跳过帧 " + skippedFrames
        }
        return Prepared(requests, debug)
    }

    private fun prepareNameSheet(frames: List<RosterFrame>, scale: Int, columns: Int): Prepared {
        val debug = mutableListOf<String>()
        val template = templateRows(frames, debug) ?: return Prepared(emptyList(), debug)
        val cells = ArrayList<RgbImage>()
        val slots = ArrayList<RosterCellSlot>()
        for (frame in frames) {
            val panel = RosterGeometry.panel(frame.image) ?: template.first
            val rows = template.second
            rows.forEachIndexed { index, row ->
                val cell = RosterGeometry.rowStrip(frame.image, panel, row)
                cells += cell
                slots += RosterCellSlot(
                    frame = frame.name,
                    frameRow = index,
                    column = slots.size % columns,
                    row = slots.size / columns,
                    order = slots.size,
                    fingerprint = RosterFingerprint.dHashFull(RosterGeometry.identityStrip(frame.image, panel, row)),
                )
            }
        }
        if (cells.isEmpty()) return Prepared(emptyList(), debug)
        val montage = RosterImages.montage(
            cells = cells,
            columns = columns,
            scale = scale,
            gap = 8,
            background = RosterGeometry.WHITE,
            grid = 0xFFCCCCCC.toInt(),
        )
        return Prepared(
            requests = listOf(
                RosterOcrRequest(
                    id = "sheet",
                    kind = RosterRequestKind.NAME_SHEET,
                    image = montage,
                    slots = slots,
                ),
            ),
            frameDebug = debug,
            montage = montage,
        )
    }

    fun runPrepared(
        prepared: Prepared,
        gateway: RosterOcrGateway,
        encoder: PngEncoder,
        onRequest: ((RosterOcrRequest, ByteArray) -> Unit)? = null,
        knownNames: List<String> = emptyList(),
    ): RosterScanResult {
        val lines = ArrayList<RosterLine>()
        var usage: String? = null
        var orderCursor = 0
        for (request in prepared.requests) {
            val png = encoder.encode(request.image)
            onRequest?.invoke(request, png)
            val response = gateway.recognize(request, png)
            if (!response.usage.isNullOrBlank()) usage = (usage ?: "") + request.id + ":" + response.usage + ";"
            val parsed = when (request.kind) {
                RosterRequestKind.FULL_PANEL -> RosterText.parseFullPanel(response.text)
                RosterRequestKind.NAME_CELL -> {
                    val cell = RosterText.parseCellText(response.text)
                    if (cell.name.isEmpty()) emptyList() else listOf(
                        RosterLine(
                            // 名次只认截图徽章的 OCR 结果；读不出来就是未知，绝不用行号顶替——
                            // 缺一行会让后续所有行号前移，用行号当名次等于把整段名次弄错。
                            rank = cell.rank ?: UNKNOWN_RANK,
                            name = cell.name,
                            role = cell.role,
                            source = request.id,
                            rankFromOcr = cell.rank != null,
                            donated = cell.donated,
                            received = cell.received,
                        ),
                    )
                }
                RosterRequestKind.NAME_SHEET -> RosterText.parseSheet(response.text, request.slots)
            }
            if (parsed.isEmpty()) prepared.frameDebug += request.id + ": OCR 文本未解析出任何行"
            val requestFingerprint = if (request.kind == RosterRequestKind.NAME_CELL) {
                RosterFingerprint.dHashFull(request.identityImage ?: request.image)
            } else {
                0L
            }
            lines += parsed.mapIndexed { index, line ->
                val fingerprint = when {
                    line.fingerprint != 0L -> line.fingerprint
                    request.kind == RosterRequestKind.NAME_CELL -> requestFingerprint
                    request.kind == RosterRequestKind.NAME_SHEET ->
                        request.slots.firstOrNull { it.frame + "#" + it.frameRow == line.source }?.fingerprint ?: 0L
                    else -> 0L
                }
                line.copy(
                    source = line.source.ifEmpty { request.id },
                    fingerprint = fingerprint,
                    order = if (line.order >= 0) line.order else orderCursor + index,
                )
            }
            orderCursor += parsed.size
        }
        // 名次补全：只用同帧内互相一致的锚点外推，其余保持未知（PRD FR-6.11）。
        val resolved = RosterRankResolver.resolve(lines)
        val mergedRows = RosterMerge.merge(resolved, knownNames)
        // 溯源：只给**实际入库**的行出图，条带取自合并时选中的那条观测（[RosterLine.traceSource]）。
        // 按整簇 source 拼接串去反查会落空或配错图；查不到（整面板路线没有逐行图）就跳过，不编造。
        val byId = prepared.requests.associateBy { it.id }
        val uploaded = mergedRows.mapNotNull { line ->
            val id = line.traceSource.ifEmpty { line.source }
            byId[id]?.let { request -> TraceRow(request.image, line.rank, line.name, id) }
        }
        return RosterScanResult(
            rows = mergedRows,
            requestCount = prepared.requests.size,
            frameDebug = prepared.frameDebug,
            usage = usage,
            uploadedRows = uploaded.sortedWith(compareBy { if (it.rank > 0) it.rank else Int.MAX_VALUE }),
        )
    }

    /** 名次未知。用 -1 而不是行号：行号在缺行时会整体偏移，拿它当名次等于制造错误数据。 */
    private const val UNKNOWN_RANK: Int = -1
}
