package com.cocwar.next.feature.identity

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.cocwar.next.core.ui.components.EmptyState

/** 四个 tab 共用的中性空态容器（居中、带页面边距，不自行占满错误视觉）。 */
@Composable
internal fun IdentityTabEmpty(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(identityContentPadding()),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(title = title, description = description)
    }
}
