package cococr

/** crop_region 诊断信息，字段与 Python info dict 一一对应。 */
data class CropInfo(
    val bands: Int,
    val bandHeights: IntArray,
    var badgeRows: Int? = null,
    var badgeSpanTop: Int? = null,
    var badgeSpanBot: Int? = null,
    var edgeSource: String = "",
    var rowCount: Int = 0,
    var droppedEdges: Int = 0,
    val bandCut: MutableList<IntArray> = mutableListOf(),
    var boundsTop: Int = 0,
    var boundsBot: Int = 0,
    var badgeRowsCrop: Int? = null,
    var cropOk: Boolean = false,
    var cropErr: List<String> = emptyList(),
)
