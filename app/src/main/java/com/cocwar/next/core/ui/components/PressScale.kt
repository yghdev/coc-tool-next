package com.cocwar.next.core.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.cocwar.next.core.ui.theme.LocalCocWarMotion

/**
 * 通用按压缩放反馈（UI-DESIGN-SPEC v3.0 §10.6）。
 *
 * 只改变绘制层 scale，不改变布局；按下 100ms 缩到 0.98，松开回弹。
 * 所有自绘可点控件（Chip / Segmented / Surface 按钮）统一使用，
 * 避免各页面自己拼 tween 或 scale 常量。
 */
@Composable
fun Modifier.pressScale(interactionSource: InteractionSource): Modifier {
    val motion = LocalCocWarMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) motion.pressScale else 1f,
        animationSpec = tween(durationMillis = motion.press, easing = motion.enterEasing),
        label = "press-scale",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
