package com.cocwar.next.feature.imports

import com.cocwar.next.domain.model.WarType

/**
 * 导入页整体状态（PRD FR-1.1 五段式：通道 → 解析 → 预览 → 确认 → 保存）。
 *
 * 文案不在这里拼：所有失败/提示都是**类型**，由界面层映射到 `strings_imports.xml`，
 * 这样可以 100% 在 JVM 单测里断言，不需要 Robolectric。
 *
 * 刻意没有单独的 `Error` 常驻态：解析失败要允许用户直接改文本，因此回落到
 * [Editing] 并带上 [ImportFailure]；保存失败留在 [Preview] 里就地展示。
 */
sealed interface ImportUiState {

    /** 当前赛事类型；预览页可切换（PRD FR-1.8）。 */
    val type: WarType

    /** 输入通道拿到的原始文本（切类型重解析时复用）。 */
    val csvText: String

    /** 通道输入态：还没有（或重新）进入预览。 */
    data class Editing(
        override val type: WarType,
        override val csvText: String = "",
        val notice: ImportNotice? = null,
        val failure: ImportFailure? = null,
    ) : ImportUiState

    /** 解析中（纯函数解析很快，这里只是防止重复点击与闪烁）。 */
    data class Parsing(
        override val type: WarType,
        override val csvText: String,
    ) : ImportUiState

    /** 预览态：草稿 + 逐行身份选择 + 提示 + 保存前校验。 */
    data class Preview(
        override val type: WarType,
        override val csvText: String,
        val data: ImportPreviewData,
    ) : ImportUiState

    /** 保存中：保留完整预览数据，界面显示进度并禁用手势重复提交。 */
    data class Saving(
        override val type: WarType,
        override val csvText: String,
        val data: ImportPreviewData,
    ) : ImportUiState
}

/** 成功读取通道时的中性提示（不是错误）。 */
sealed interface ImportNotice {

    data object ClipboardLoaded : ImportNotice

    data class FileLoaded(val fileName: String) : ImportNotice

    /** 在 App 内识别完成（v3.5 FR-7）：CSV 已填入输入框。 */
    data object Recognized : ImportNotice
}

/** 导入链路的失败类型；界面据此显示中文文案（PRD FR-1.4 / FR-1.6 / 7.5）。 */
sealed interface ImportFailure {

    data object EmptyInput : ImportFailure

    data object ClipboardEmpty : ImportFailure

    data object ClipboardUnavailable : ImportFailure

    data object FileRead : ImportFailure

    /** 解析失败：携带解析器给出的中文原因，不产出任何数据（FR-1.2 / 7.5）。 */
    data class Parse(val messages: List<String>) : ImportFailure

    /** 该自然月联赛已满 7 场（FR-1.6 / 4.3.1）。 */
    data class LeagueMonthFull(val year: Int, val month: Int) : ImportFailure

    /** 保存前的聚合校验失败。 */
    data class Validation(val messages: List<String>) : ImportFailure

    /** 新成员名字与既有身份冲突（4.2.2 / FR-6.6）。 */
    data class MemberNameConflict(val name: String) : ImportFailure

    /**
     * 这批截图已经导入过（阶段3B）：一个批次最多落一场，事务已整体回滚。
     *
     * [ordinal] 是已落库那场的「第 N 场」；取不到时用战报名 [eventName] 兜底，
     * 保证任何一条路径上都给用户一句人话，而不是 SQL 约束异常。
     */
    data class DuplicateBatch(val eventName: String, val ordinal: Int?) : ImportFailure

    /** 其他保存失败（事务已整体回滚，FR-1.6）。 */
    data class Commit(val detail: String?) : ImportFailure
}
