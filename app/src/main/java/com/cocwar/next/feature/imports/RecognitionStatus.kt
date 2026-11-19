package com.cocwar.next.feature.imports

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.cocwar.next.R
import com.cocwar.next.core.ui.theme.LocalCocWarColors
import com.cocwar.next.core.ui.theme.LocalCocWarShapes
import com.cocwar.next.core.ui.theme.LocalSpacing

/**
 * 「在 App 内识别」的状态条（v3.5 FR-7）。
 *
 * 识别是轻量的过程态：进行中给一句进度、失败给一句人话即可，
 * 不占用整页（页面主体仍是材料卡与 CSV 输入框）；严重结果走解析链路自己的报错。
 */
@Composable
internal fun RecognitionStatusStrip(
    recognition: RecognitionUi,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalSpacing.current
    val colors = LocalCocWarColors.current
    val shapes = LocalCocWarShapes.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(spacing.x1)) {
        when (recognition) {
            is RecognitionUi.Running -> Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shapes.inset)
                    .background(colors.infoContainer)
                    .padding(horizontal = spacing.x3, vertical = spacing.x2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.imports_recognize_running,
                        recognition.done,
                        recognition.total,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onInfoContainer,
                )
            }

            is RecognitionUi.Failure -> Text(
                text = recognitionMessage(recognition.reason),
                style = MaterialTheme.typography.bodySmall,
                color = colors.error,
            )
        }
    }
}

/** 识别失败类型 → 一句人话（与 importFailureMessage 同一映射纪律）。 */
@Composable
internal fun recognitionMessage(reason: RecognitionFailure): String = when (reason) {
    RecognitionFailure.MissingKeys -> stringResource(R.string.imports_recognize_missing_keys)
    is RecognitionFailure.ReadFrame -> stringResource(R.string.imports_recognize_read_frame, reason.fileName)
    RecognitionFailure.NoFrames -> stringResource(R.string.imports_recognize_no_frames)
    is RecognitionFailure.Network -> stringResource(R.string.imports_recognize_network, reason.detail)
}
