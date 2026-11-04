package com.cocwar.next.core.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.cocwar.next.core.ui.components.MonthPickerDialog

/** 月份选择器浅色/深色预览（空月份可选、1–12 网格）。 */
@Preview(name = "MonthPicker · 浅色", showBackground = true, widthDp = 411, heightDp = 520)
@Composable
private fun MonthPickerLightPreview() {
    PreviewScaffold(darkTheme = false) {
        MonthPickerDialog(
            initialYear = 2026,
            initialMonth = 11,
            onMonthSelected = { _, _ -> },
            onDismissRequest = {},
            title = "选择月份",
            closeLabel = "关闭",
            previousYearContentDescription = "上一年",
            nextYearContentDescription = "下一年",
            yearLabel = { "${it}年" },
            monthLabel = { "${it}月" },
        )
    }
}

@Preview(name = "MonthPicker · 深色", showBackground = true, widthDp = 411, heightDp = 520)
@Composable
private fun MonthPickerDarkPreview() {
    PreviewScaffold(darkTheme = true) {
        MonthPickerDialog(
            initialYear = 2026,
            initialMonth = 3,
            onMonthSelected = { _, _ -> },
            onDismissRequest = {},
            title = "选择月份",
            closeLabel = "关闭",
            previousYearContentDescription = "上一年",
            nextYearContentDescription = "下一年",
            yearLabel = { "${it}年" },
            monthLabel = { "${it}月" },
        )
    }
}
