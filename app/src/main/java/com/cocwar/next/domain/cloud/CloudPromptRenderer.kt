package com.cocwar.next.domain.cloud

/** 云端提示词任务类型：决定追加哪份固定输出契约。 */
enum class CloudPromptTask {
    WAR_REPORT,
    ROSTER,
}

/**
 * 云端提示词渲染（PRD FR-7.2 / FR-9.x 的云通道版本）。
 *
 * 用户模板来自 [CloudPromptSettings]，可在 UI 里自由编辑；本渲染器只做两件事：
 * 1. 替换占位符 [CloudPrompts.PLACEHOLDER_ROSTER] / [CloudPrompts.PLACEHOLDER_IMAGE_COUNT]；
 * 2. 按开关在末尾追加**固定 JSON 输出契约**（用户不应删，但可关闭追加）。
 *
 * 不强制模板必须包含占位符：用户可能自己写好名单或数量，渲染器只替换出现的那部分。
 */
object CloudPromptRenderer {

    /** 名单不注入（或开关关闭）时的占位文案。 */
    const val NO_ROSTER_PLACEHOLDER: String = "（未注入名单）"

    /**
     * 渲染云端提示词。
     *
     * @param template 用户模板（来自 CloudPromptSettings）；
     * @param roster 在册名字；[includeRoster] = true 且非空时用「、」连接后替换 `{{roster}}`；
     * @param imageCount 本次上传的截图张数，替换 `{{image_count}}`；
     * @param task 决定追加战报还是花名册的输出契约；
     * @param includeRoster false（或名单为空）时 `{{roster}}` 替换为「（未注入名单）」；
     * @param appendOutputContract true 时追加固定 JSON 输出契约；模板里已含同一契约则不再重复追加。
     */
    fun render(
        template: String,
        roster: List<String>,
        imageCount: Int,
        task: CloudPromptTask,
        includeRoster: Boolean,
        appendOutputContract: Boolean,
    ): String {
        require(imageCount >= 0) { "截图张数不能为负：$imageCount" }

        val rosterText = if (includeRoster && roster.isNotEmpty()) {
            roster.joinToString("、")
        } else {
            NO_ROSTER_PLACEHOLDER
        }

        var rendered = template
            .replace(CloudPrompts.PLACEHOLDER_IMAGE_COUNT, imageCount.toString())
            .replace(CloudPrompts.PLACEHOLDER_ROSTER, rosterText)

        if (appendOutputContract) {
            val contract = when (task) {
                CloudPromptTask.WAR_REPORT -> CloudPrompts.WAR_OUTPUT_CONTRACT
                CloudPromptTask.ROSTER -> CloudPrompts.ROSTER_OUTPUT_CONTRACT
            }
            if (!rendered.contains(contract)) {
                rendered = rendered.trimEnd() + "\n\n" + contract
            }
        }
        return rendered
    }
}
