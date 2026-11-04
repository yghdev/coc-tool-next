package com.cocwar.next.core.ui.theme

import androidx.compose.ui.graphics.Color

// 基础色板：墨绿 + 黄铜（与产品「战报工具」的档案感一致）。
// 具体色值可在后续 UI 精修阶段调整，但所有 Composable 只能引用主题色，不写死颜色。

internal val LedgerGreen40 = Color(0xFF2E4B3F)
internal val LedgerGreen80 = Color(0xFF9BD0B8)
internal val Brass40 = Color(0xFF7A5C1E)
internal val Brass80 = Color(0xFFE8C97A)
internal val Slate40 = Color(0xFF4B5D63)
internal val Slate80 = Color(0xFFB3C8CE)

internal val LightBackground = Color(0xFFFFFBFE)
internal val LightSurface = Color(0xFFFFFFFF)
internal val LightSurfaceVariant = Color(0xFFE7E0E5)
internal val LightOnSurface = Color(0xFF1C1B1F)

internal val DarkBackground = Color(0xFF1C1B1F)
internal val DarkSurface = Color(0xFF242327)
internal val DarkSurfaceVariant = Color(0xFF49454F)
internal val DarkOnSurface = Color(0xFFE6E1E5)
