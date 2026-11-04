package com.cocwar.next.core.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * 圆角 Token（UI-DESIGN-SPEC 4.3）。
 *
 * M3 [Shapes] 只有五档，spec 的小标签 6 / 按钮 8 / 输入框 10 / 卡片 12 / 重点卡片 16 /
 * 底部弹窗 24 需要在组件中按语义取用，因此额外暴露 [CocWarShapeTokens]。
 * 页面与组件禁止再写 `RoundedCornerShape(x.dp)`。
 */
@Immutable
data class CocWarShapeTokens(
    /** 小标签（StatusChip 等）。 */
    val tag: RoundedCornerShape = RoundedCornerShape(6.dp),
    /** 小型按钮。 */
    val button: RoundedCornerShape = RoundedCornerShape(8.dp),
    /** 输入框。 */
    val input: RoundedCornerShape = RoundedCornerShape(10.dp),
    /** 普通卡片。 */
    val card: RoundedCornerShape = RoundedCornerShape(12.dp),
    /** 重点内容卡片。 */
    val cardEmphasis: RoundedCornerShape = RoundedCornerShape(16.dp),
    /** 底部弹窗。 */
    val bottomSheet: RoundedCornerShape = RoundedCornerShape(24.dp),
    /** 圆形（头像/图标容器）。 */
    val circle: RoundedCornerShape = RoundedCornerShape(percent = 50),
)

val CocWarShapeTokensDefault = CocWarShapeTokens()

/** 映射到 MaterialTheme.shapes，标准 M3 组件自动获得统一圆角。 */
val CocWarMaterialShapes: Shapes = Shapes(
    extraSmall = CocWarShapeTokensDefault.tag,
    small = CocWarShapeTokensDefault.button,
    medium = CocWarShapeTokensDefault.card,
    large = CocWarShapeTokensDefault.cardEmphasis,
    extraLarge = CocWarShapeTokensDefault.bottomSheet,
)

val LocalCocWarShapes = staticCompositionLocalOf { CocWarShapeTokensDefault }
