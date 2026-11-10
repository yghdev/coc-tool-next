package com.cocwar.next.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * 圆角 Token（UI-DESIGN-SPEC v2.0 §4.3）。
 *
 * v2.0 换向「大厂中性白」后，圆角承担品牌感：按钮与标签用**全圆角胶囊**，
 * 卡片 16dp、重点卡 20dp、浮层 28dp，输入框 12dp（不用胶囊，避免多行错乱）。
 * 页面与组件禁止再写 `RoundedCornerShape(x.dp)`。
 */
@Immutable
data class CocWarShapeTokens(
    /** 标签 / Chip：胶囊（抖音、小红书式小标签）。 */
    val tag: RoundedCornerShape = RoundedCornerShape(percent = 50),
    /** 按钮：胶囊。 */
    val button: RoundedCornerShape = RoundedCornerShape(percent = 50),
    /** 输入框：12dp（多行输入不用胶囊）。 */
    val input: RoundedCornerShape = RoundedCornerShape(12.dp),
    /** 普通卡片：16dp。 */
    val card: RoundedCornerShape = RoundedCornerShape(16.dp),
    /** 重点内容卡片：20dp。 */
    val cardEmphasis: RoundedCornerShape = RoundedCornerShape(20.dp),
    /** 浮层（Dialog / BottomSheet）：28dp。 */
    val bottomSheet: RoundedCornerShape = RoundedCornerShape(28.dp),
    /** 内嵌分组容器（卡内二级分组，只填充不描边）：12dp。 */
    val inset: RoundedCornerShape = RoundedCornerShape(12.dp),
    /** 圆形（头像 / 图标容器 / 中心动作按钮）。 */
    val circle: RoundedCornerShape = RoundedCornerShape(percent = 50),
)

val CocWarShapeTokensDefault = CocWarShapeTokens()

/**
 * 映射到 MaterialTheme.shapes，标准 M3 组件自动获得统一圆角。
 *
 * 注意 extraSmall 必须给输入框（M3 TextField 用 extraSmall），
 * small 给 Chip（胶囊），medium 给 Card（16dp）——三者不能互相顶替。
 */
val CocWarMaterialShapes: Shapes = Shapes(
    extraSmall = CocWarShapeTokensDefault.input,
    small = CocWarShapeTokensDefault.tag,
    medium = CocWarShapeTokensDefault.card,
    large = CocWarShapeTokensDefault.cardEmphasis,
    extraLarge = CocWarShapeTokensDefault.bottomSheet,
)

val LocalCocWarShapes = staticCompositionLocalOf { CocWarShapeTokensDefault }
