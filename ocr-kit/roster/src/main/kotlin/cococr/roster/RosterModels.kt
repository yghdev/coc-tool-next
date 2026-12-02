package cococr.roster

import cococr.RgbImage
import cococr.TraceRow

/** 一帧花名册截图（原始整图）。 */
data class RosterFrame(val name: String, val image: RgbImage)

/**
 * 一条花名册行。
 *
 * [rank] 为游戏内名次（截图左侧绿色徽章里的数字）；OCR 没读到时为 -1，
 * 由调用方用行内序号兜底，报告里会标出来。
 */
data class RosterLine(
    val rank: Int,
    val name: String,
    val role: String,
    val source: String = "",
    val rankFromOcr: Boolean = false,
    /**
     * 近期增援 / 近期收到的数字（花名册行右侧两列）。
     *
     * 为什么读这两个字段：名字是 OCR 最容易读错的字段，而名次会缺失、职位只有四种，
     * 三者都不足以判断「两条观测是不是同一个人」。捐赠数是两个独立的数字列，
     * 同一成员跨帧必然一致，不同成员同时撞上两个非零数字的概率极低。
     * 读不出来为 null（0 是合法值，代表「没有增援/收到」，与「没读到」必须区分）。
     */
    val donated: Int? = null,
    val received: Int? = null,
    /** 行图像 dHash；0 = 未计算（A 整面板路线没有逐行图）。 */
    val fingerprint: Long = 0L,
    /** 首次出现顺序（帧序 + 帧内行序）；-1 = 未指定。 */
    val order: Int = -1,
    /**
     * 合并时实际选中的那条观测的来源 id（单个请求，不含逗号）。
     *
     * [source] 是整簇所有来源的拼接，只适合展示；溯源长图必须用**保留下来的那一条**的条带，
     * 否则图上的行和库里那行对不上。空串 = 整面板路线，没有逐行图。
     */
    val traceSource: String = "",
)

/** 三条流水线：A 整段面板 / B 单行名字格 / C 裁剪后拼接成网格。 */
enum class RosterPipeline { FULL_PANEL, NAME_CELL, NAME_SHEET }

enum class RosterRequestKind { FULL_PANEL, NAME_CELL, NAME_SHEET }

/** 拼接网格里一个格子的来源（行列 → 帧与帧内行号）。 */
data class RosterCellSlot(
    val frame: String,
    val frameRow: Int,
    val column: Int,
    val row: Int,
    val order: Int,
    /** 该格子的行图像 dHash，供名字不可靠时去重。 */
    val fingerprint: Long = 0L,
)

/** 一次 OCR 请求：图片 + 元数据；PNG 由调用方编码后交给网关。 */
data class RosterOcrRequest(
    val id: String,
    val kind: RosterRequestKind,
    val image: RgbImage,
    /** 不含名次、含联赛/大本/名字/职位的整行图；用于视觉去重。 */
    val identityImage: RgbImage? = null,
    /** 只含左侧名次徽章的图；用于 OCR 前按名次去重。 */
    val rankImage: RgbImage? = null,
    val slots: List<RosterCellSlot> = emptyList(),
)

/** OCR 返回：原文 + 可选 usage（费用统计用）+ 供应商标识。 */
data class RosterOcrResponse(
    val text: String,
    val usage: String? = null,
    val provider: String = "",
)

data class RosterScanResult(
    val rows: List<RosterLine>,
    val requestCount: Int,
    val frameDebug: MutableList<String> = mutableListOf(),
    val usage: String? = null,
    /**
     * 实际上传并最终入库的行条带，按名次升序。
     *
     * 用合并后的行反查请求：合并会丢掉跨帧重复行，只有 [rows] 里的行才和库里数据一一对应，
     * 拿未合并的请求拼图会多出重复条带，溯源就对不上了。
     */
    val uploadedRows: List<TraceRow> = emptyList(),
)

/**
 * 联网 OCR 的占位异常。
 *
 * 本期只做离线部分：真正接入供应商时实现 [RosterOcrGateway]，CLI 只需把
 * `--text-dir` 网关换成在线网关，流水线 / 解析 / 合并 / 报告都不改。
 */
class RosterOcrPendingException(message: String) : Exception(message)
