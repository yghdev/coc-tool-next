package com.cocwar.next.domain.guide

/** 使用说明的一个区块（PRD FR-12.2）；标题使用附录 A 的标准称谓。 */
data class GuideSection(
    val title: String,
    val entries: List<GuideEntry>,
) {
    init {
        require(title.isNotBlank()) { "说明区块标题不能为空" }
        require(entries.isNotEmpty()) { "说明区块「$title」不能为空" }
    }
}

/** 使用说明中的一条内容：普通段落，或字段词条（词条 + 解释）。 */
sealed interface GuideEntry {
    data class Paragraph(val text: String) : GuideEntry {
        init {
            require(text.isNotBlank()) { "说明段落不能为空" }
        }
    }

    data class Term(val term: String, val text: String) : GuideEntry {
        init {
            require(term.isNotBlank()) { "词条名不能为空" }
            require(text.isNotBlank()) { "词条解释不能为空" }
        }
    }
}

/**
 * 使用说明内容（PRD FR-12 / FR-12.2）。
 *
 * 与界面分离、集中在一个对象里便于校对（FR-12.2 最后一句）。文案必须与**产品现状**一致：
 * - 已实现能力才可写成「可以这样做」；
 * - 未实现能力只能出现在「已知局限」里，并且要写清当前替代方案；
 * - 用词以 PRD 附录 A 为准（战报 / 花名册 / 在册 / 出刀 / 空刀 / 使用进攻 / 第 N 场 / 星率…）。
 */
object GuideContent {

    /** 已知局限区块标题（内容按需在 UI 中高亮提示）。 */
    const val KNOWN_LIMITATIONS_TITLE: String = "已知局限"

    val sections: List<GuideSection> = listOf(
        GuideSection(
            title = "开始使用",
            entries = listOf(
                GuideEntry.Paragraph(
                    "本工具用于记录并统计部落冲突的部落战与联赛战报。数据只保存在本机，" +
                        "默认离线：不配置识别 Key 时全程不联网；只有你主动使用「在 App 内识别」时才会联网，" +
                        "且只上传裁剪后的表格区域。没有账号，也没有同步。",
                ),
                GuideEntry.Paragraph(
                    "导入一场战报：进入「导入」→ 粘贴 CSV、读取剪贴板或选择 CSV 文件 → " +
                        "在预览页核对成员身份与数值 → 保存。",
                ),
                GuideEntry.Paragraph(
                    "CSV 通道每行一名成员，部落战 7 列：成员名,排名,总星数,进攻1摧毁率," +
                        "进攻2摧毁率,进攻1对手序号,进攻2对手序号；联赛只有 1 次进攻，第 5、7 列留空" +
                        "（填 0 也按「没有第二刀」处理，只有真的填了摧毁率或对手序号才会被拒绝）。",
                ),
                GuideEntry.Paragraph(
                    "总星数直接抄游戏显示的有效贡献值，不要自己把每次进攻的星数相加；" +
                        "空刀填 0（不是留空）；看不清填 -1，预览页会标出让你核对。",
                ),
                GuideEntry.Paragraph(
                    "想让 App 直接读截图：在「导入」页切到「截图」模式 → 选一批战报截图 → " +
                        "「在 App 内识别」。识别结果会回填到 CSV 模式，再走同一套预览与保存流程。" +
                        "未配置识别 Key 时，也可以复制提示词，把截图交给外部 AI 后粘贴 CSV 回来。",
                ),
                GuideEntry.Paragraph(
                    "想直接截游戏画面：在设置 → 截图工具里开启悬浮球与「战簿截屏」无障碍服务后，" +
                        "游戏里长按悬浮球会打开「截战报 / 截花名册」菜单，选择类型后自动连续截多张原图（不拼长图）；" +
                        "短按悬浮球直接启动游戏。截图保存在应用内部的「截图图库」，不进系统相册。" +
                        "无障碍必须由用户手动开启；如果系统回收了服务，App 会尝试自动重连，仍失败时按页面提示重试即可。",
                ),
            ),
        ),
        GuideSection(
            title = "字段说明",
            entries = listOf(
                GuideEntry.Term("序号", "成员在本场战报里的显示排名，也就是截图行序；成员表按它升序。"),
                GuideEntry.Term("对手序号", "被打的对手在对面名单里的位次（1~50）；没记录时按对位处理。"),
                GuideEntry.Term("越位 ↑ / 对位 — / 下位 ↓", "对手序号小于 / 等于 / 大于本人序号。"),
                GuideEntry.Term("出刀", "该场至少有一次进攻的摧毁率大于 0；有进攻行不等于出刀。"),
                GuideEntry.Term("空刀", "某个进攻槽没打（摧毁率 0），或该场一次都没打。"),
                GuideEntry.Term("使用进攻", "摧毁率大于 0 的进攻次数合计，不含空刀占位。"),
                GuideEntry.Term("第 N 场", "联赛里的某一场战报（1~7）。"),
                GuideEntry.Term("参战 / 总场", "出现过的场次数 ÷ 场次总数；是场次口径，不是槽位口径。"),
                GuideEntry.Term("星率", "有效贡献星数 ÷（使用进攻次数 × 3）。"),
                GuideEntry.Term(
                    "有效贡献星数",
                    "该成员为部落实际增加的星数，等于游戏显示的成员总星数；补刀只补差，不重复计。",
                ),
                GuideEntry.Term(
                    "原始攻击星数",
                    "单次进攻本身打掉的星数（0~3），只用于展示与核对，不参与求和。",
                ),
            ),
        ),
        GuideSection(
            title = "统计口径",
            entries = listOf(
                GuideEntry.Paragraph(
                    "月度总览按所选月份 + 类型统计：场次、总星数、进攻率、三星率、场均摧毁率，" +
                        "以及逐场卡片；筛选到没有数据的月份时显示空态，不会自动跳到别的月份。",
                ),
                GuideEntry.Paragraph(
                    "成员月度统计按成员身份聚合（同名两人各自成行）：参战 = 出现过的场次，" +
                        "出刀 = 其中有进攻的场次，空刀 = 参战 − 出刀；场均星 = 总星数 ÷ 参战。",
                ),
                GuideEntry.Paragraph(
                    "预警视图列出当月参与过但一次都没出刀的在册成员，按空刀场次从多到少排序。",
                ),
                GuideEntry.Paragraph(
                    "联赛赛季页按自然月展示已录的 1~7 场：满场率的分母是该月已录场次，不是固定 7；" +
                        "详细公式见统计口径说明（docs/RULES.md）。",
                ),
                GuideEntry.Paragraph(
                    "月份固定按东八区（UTC+8）的自然月归档，不随设备时区变化；联赛不会跨自然月。",
                ),
            ),
        ),
        GuideSection(
            title = "成员管理",
            entries = listOf(
                GuideEntry.Paragraph(
                    "「成员身份」页用于处理同名与关联错误：改名只改当前显示名，历史战报里的原始名字不变；" +
                        "合并把两个身份并成一个，若两人在同一场战报里同时出现过会被拒绝。",
                ),
                GuideEntry.Paragraph(
                    "合并时若两个身份都在花名册里，需要选择保留哪一条在册记录；" +
                        "改名与合并前会自动备份，失败不会写入一半数据。",
                ),
                GuideEntry.Paragraph(
                    "「花名册 → 批量更新」按粘贴的名字与职位硬替换在册集合：先预览新增 / 职位变更 / " +
                        "移出 / 无变化四类，确认后才应用；空名单不执行，超过 50 人会拒绝。" +
                        "名单文本也可以来自外部 AI（弹层里能直接复制花名册提示词）。",
                ),
                GuideEntry.Paragraph(
                    "同一场内允许重名：不再自动编号，展示用名次/行序区分；身份只看 memberId；" +
                        "跨场关联与统计都按成员身份计算，不按名字。",
                ),
            ),
        ),
        GuideSection(
            title = "数据与备份",
            entries = listOf(
                GuideEntry.Paragraph(
                    "数据保存在本机 Room 数据库；截图原图不在数据库里，也不会进入备份。",
                ),
                GuideEntry.Paragraph(
                    "「数据管理 → 导出备份」生成 ZIP（战报 / 成员 / 花名册），这是唯一的恢复后路；" +
                        "换手机时先导出 ZIP，在新手机安装后导入即可。",
                ),
                GuideEntry.Paragraph(
                    "距上次导出超过 14 天且期间数据有变化时，数据管理页会提醒备份；" +
                        "导入备份前会自动再存一份本地备份（保留最近 5 份）。",
                ),
                GuideEntry.Paragraph(
                    "清空后导入会先自动备份；本机与备份冲突时默认保留本机，也可逐条选择采用备份。",
                ),
            ),
        ),
        GuideSection(
            title = KNOWN_LIMITATIONS_TITLE,
            entries = listOf(
                GuideEntry.Paragraph(
                    "截图识别需要配置可用的识别 Key，且只上传裁剪后的表格区域；不配置 Key 时仍可粘贴 CSV。" +
                        "在线识别结果可能读错名字、星数或摧毁率，保存前必须在预览页逐项核对，必要时手改。",
                ),
                GuideEntry.Paragraph(
                    "同名成员的跨场自动匹配是启发式：可能标为「待确认」，请在「成员身份」页核对；" +
                        "名字可以相同，跨场关联一律看 memberId。",
                ),
                GuideEntry.Paragraph(
                    "本工具按单人、单部落使用设计，不提供账号、同步与分享链接。",
                ),
            ),
        ),
    )
}