package cococr

import kotlinx.serialization.Serializable

/** 一条解析出的逻辑成员行（对应 Python 版 dict：rank/name/a1p/a2p/a1t/a2t/a1u/a2u/labels/layout/issues）。 */
@Serializable
data class OcrRow(
    val rank: Int,
    var name: String = "",
    var a1p: Int? = null,
    var a2p: Int? = null,
    var a1t: String = "",
    var a2t: String = "",
    var a1u: Boolean = false,
    var a2u: Boolean = false,
    var labels: Int = 0,
    var layout: String = "A",
    var issues: MutableList<String> = mutableListOf(),
    var stars: Int = -1,
    var source: String = "",
    var interior: Boolean = false,
    var nameRaw: String = "",
    var nameDist: Int? = null,
    var reocr: MutableList<String> = mutableListOf(),
    var sources: MutableList<String> = mutableListOf(),
    var starsText: Int? = null,
)
