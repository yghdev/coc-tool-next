# 战簿 UI 优化方案 v3.0 · 暖砂墨玉（含 v3.1 精修 / v3.2 列表改版 / v3.3 细节精修）

**版本：** v3.0（2026-11-18），v3.1 精修（2026-11-18），v3.2 列表改版（2026-11-19），v3.3 细节精修（2026-11-19）
**适用：** COC War Tool / 战簿 Android（Compose Material 3）
**输入：** docs/research/mobile-ui/ 六份调研、当前工作树源码、docs/screenshots/audit-2026-11/current-*.png 实机截图
**定位：** 本文件是「设计修改计划」，也是后续设计规范整合（docs/UI-DESIGN-SPEC.md v3.3）的母文档。

---

## 0.1 v3.1 精修（2026-11-18）

v3.0 实机验收后，用户指出三组具体问题，本轮按「减少色块拼接、降低按钮重量、缩短详情动线」精修：

1. **主按钮不再纯黑/纯白**：PrimaryButton 从 `primary`（浅色墨黑 / 深色近白）改为 `secondary`（墨玉 accent）；浅色 #0E6B5B 底白字（6.42:1）、深色 #6FD6C0 底 #06182E 字（10.24:1），均过 WCAG AA。ConfirmDialog 的非危险确认按钮同步。
2. **顶栏/底栏回归页面底**：AppTopBar、AppBottomBar 容器由 `surface` 改为 `background`，白色只属于内容卡，消除「白顶栏—灰带—白卡—灰底」的模块拼接。
3. **战报列表卡片化**：列表由通栏白行 + 行间分隔线改为页面水平缩进内的独立 16dp 圆角白卡，卡间 8dp；本月赛季行压缩为 48dp 轻量单行（无底色、无两行说明、无 4dp 进度条）。
4. **详情页重排**：顺序固定为 基本信息 → 统计 → 待补录 → 空刀公示 → 成员明细 → 导出；空刀公示前移到 40 人成员表之前，不再需要翻很多屏。
5. **规范同步**：UI-DESIGN-SPEC 版本升至 v3.1，修订 §2.2 / §4.1.1 / §7.2 / §7.3 / §8 / §15 / §16。

---

## 0.2 v3.2 列表改版（2026-11-19）

用户按三张参考图重排了三处列表，目标是「一行里先看身份，下一行看数字」：

1. **统计逐场**（图 1）：标题行「01 / 120 ★ / 日期」+ 四格等宽指标（三星次数、使用进攻、三星率、进攻率）；不再显示战报名——列表要的是可比较的数字，不是每条重复一次的长名称。
2. **统计成员**（图 2）：列头「昵称 / 职位」+ 三格指标（出刀/参战、场均星、三星率）；未参战的灰胶囊删除，三格值统一「—」。
3. **详情成员表**（图 3）：列头「序号 / 昵称 / 职位」；两刀由并排灰格改成左侧竖排两行（标签 + 摧毁率 + 关系箭头），右侧是大号总星数 + 一颗星。

三处共用一件东西：`StatsMetricCell`——标签 `bodySmall` 二级灰 + 值 `CocWarNumericStyles.title` 一级灰，**左对齐**、值不带单位。左对齐是刻意的：右对齐的四列在窄屏会形成参差的「表格尾巴」，左对齐让每格从同一根竖线起读。

---

## 0.3 v3.3 细节精修（2026-11-19）

用户指出三组细节问题，本轮按「按压反馈跟形状、低频筛选不占首屏、二级页按钮同属浅色系」修正：

1. **胶囊按压反馈**：`ChoiceChip` / `SegmentedModeSwitcher` / `RoleChip` 不再把 ripple 画在 48dp 触控盒上；改为 0.98 缩放 + 胶囊内浅色按下底。`MonthPickerDialog` 的月份胶囊先 `clip` 再 `clickable`，ripple 被裁成胶囊。
2. **成员页删除职位筛选胶囊**：搜索已在顶栏、职位已在行内；`RosterRoleFilterRow` 与 `roleFilter` 状态一并删除，列表直接进入「在册 N / 50 人」。
3. **二级页按钮统一浅色系**：`PrimaryButton` 增加 `PrimaryButtonTone.Tonal`（浅玉底 + 深玉字）；数据与安全、备份流程、成员详情、截图工具、身份待确认、在线识别 Key 的主操作改 tonal。成对动作（导出/导入、取消/确认、改职位/移出、无障碍设置/测试截屏）改左右排列。
4. **规范同步**：UI-DESIGN-SPEC 升 v3.3，修订 §7.4 / §8 / §10.2 / §15 / §16。

---

## 0. 结论先行

当前界面不是「功能问题」，而是**设计系统进入平台期**：中性白 + 纯白卡 + 墨黑胶囊 + 蓝色点缀在 v2.0 是一次正确纠偏，但沿用至今已经成为新的「安全模板」——颜色没有品牌记忆、按钮只有黑/描边两级、筛选控件被 48dp 触控目标撑得笨重、底栏没有选中指示、每页黑块过多，用户感知就是「不精致、按钮重、色调老套」。

v3.0 的方向不是再换一套模板，而是**把「信息密度高」变成品牌资产**：

> **暖砂纸感中性色 + 墨玉强调色 + 更轻的控件 + 更明确的按压反馈。**
> 一句话：像一本被翻旧了的战报手账，而不是一张后台管理系统的白色表格。

目标是让用户在每个高频动作上感到：
1. 页面更暖、更安静，眼睛不累；
2. 主操作永远只有一个，按钮有「按下去」的回应；
3. 筛选/分段控件不再像一排黑色积木；
4. 底栏、顶栏、列表的层级一眼可读；
5. 打开任意页面，都像同一个产品。

---

## 1. 大厂移动端调研提炼

### 1.1 参考对象与可借用手法

| 来源 | 核心观察 | 对「战簿」的用法 |
|---|---|---|
| Apple HIG（Buttons / Tab bars / Materials / Motion） | 控件是内容的功能层，不是装饰；tab bar 3–5 项；触控目标 ≥44pt；材质只服务于层级 | 保留 5 槽底栏与 48dp 触控；不搬 Liquid Glass 的透明模糊——离线工具不需要玻璃 |
| Material 3 / M3 Expressive（2025） | 颜色角色化、tonal surface、state layer、弹簧式 motion physics；「more sizes, shapes, functionality, visual emphasis」 | 只用 token 与状态层，不引入 M3E 组件（当前 material3 1.3.2 不可用）；用更轻的 tonal 选中态替代黑色填充 |
| Samsung One UI（Button / Color system） | 「Background color can be used to emphasize buttons, but only one button style should be used on any given screen」；色彩丰富但饱和度受控 | 每屏最多一个 filled 主按钮；其余动作用 tonal / text；强调色只做状态编码 |
| Linear / Notion（极简效率工具） | 密集但安静：靠对齐、字重、1px 淡线，不靠大留白；分隔线低对比但不消失 | 列表行 72dp + 12dp 内缩淡线；卡片边框用可见的 border，不再「白上白」 |
| 小红书 / 抖音（中文移动端） | 5 槽底栏 + 中心动作；胶囊标签；选中态有明确指示器 | 底栏加 icon pill 选中指示；筛选 chip 降到 36dp 视觉高度，保留 48dp 触控 |
| 微信 / 支付宝（工具型） | 分组列表克制、标题小、行高稳定；设置页以「行」为单位，不用彩色图标墙 | 设置分组标题改 14sp 次要色；行图标容器缩到 28dp，去掉 32dp 灰块压迫感 |

### 1.2 十条可执行设计准则（本项目版）

1. **内容先行**：先保证信息密度与可读性，再谈装饰；任何装饰元素如果删掉不影响理解，就删掉。
2. **一个主操作**：每屏最多一个 filled 主按钮；次级动作用 tonal，第三级用 text。
3. **强调色预算**：一屏强调色（墨玉）≤3 处，填充面积 ≤5%；强调色只用于选中、链接、进度、关键数据。
4. **层级靠字重 + 灰度 + 位置**，不靠字号跳级；一屏字号不超过 3 档。
5. **文字灰阶 3 档**：primary / secondary / tertiary；正文永远 ≥4.5:1。
6. **面差必须可感知**：页面底与白卡 ≥1.10:1；嵌容器与卡面 ≥1.03:1；描边对白 ≥1.3:1。
7. **触控 48dp，视觉可更小**：chip 可 32–36dp 高，但触控必须 48dp；图标按钮 44dp 视觉 + 48dp 触控。
8. **状态三重编码**：颜色 + 图标/形状 + 文字；禁止只靠颜色表达成功/失败。
9. **微交互只表达状态**：按压 scale 0.98 + 100ms；选中态 160ms；页面转场 280–300ms；不做无意义的循环动画。
10. **系统一致性**：所有颜色、字号、圆角、间距、动效只能来自 token；新增 token 必须同批更新测试与规范。

### 1.3 明确不做什么

- 不做 Liquid Glass / 毛玻璃 / 大面积渐变；
- 不做全站 iOS 大标题或超大留白；
- 不引入 Material 3 Expressive 的 dynamic color / shape morph（当前依赖不支持，且会削弱数据工具的中性）；
- 不做游戏 HUD 式金色、火焰、金属、发光；
- 不为每个数据点造一张彩色卡片；
- 不把底栏扩到 6 槽，也不把中心导入做成悬浮凸起。

---

## 2. 现状诊断

### 2.1 P0：影响「精致感」的系统性问题

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| P0-1 | 色板冷、旧、无品牌 | core/ui/theme/Color.kt 浅色底 #F2F3F5、蓝 #2563EB；纯白卡 + 墨黑 + 蓝是 2020 年前后通用后台模板 | 用户所说「色调老套」的第一来源 |
| P0-2 | 描边实际不可见 | Color.kt:234 outlineVariant = surfaceSecondary，对白仅 1.15:1；SectionCard.kt:60、ChoiceChip.kt:45 全部变「白上白」 | 卡片、分割线、未选中 chip 像没画；界面显得「糊」 |
| P0-3 | 标题层级弱 | AppTopBar.kt:47 用 titleLarge 18sp，与规范 §6.3 的 22sp 不一致 | 每个页面第一眼缺乏「大厂标题」的确定感 |
| P0-4 | 按钮只有黑/描边两级，且无按压反馈 | PrimaryButton.kt 所有主操作墨黑填充；SecondaryButton.kt 所有次级操作 1px 描边；M3 默认 ripple 之外无 scale/状态层 | 一屏出现 3–6 个黑块，按钮「重」且「按下去没感觉」 |
| P0-5 | 筛选/分段控件视觉过高 | ChoiceChip.kt:47 heightIn(min=48dp)；SegmentedModeSwitcher.kt:52、StatsViewSwitcher.kt:33-38 同；成员页筛选整条约 72dp | 首屏被控件吃掉，像「一堆药丸」 |
| P0-6 | 底栏没有选中指示 | AppBottomBar.kt 仅颜色/字重变化 | 用户不知道当前在哪个一级页，导航感弱 |
| P0-7 | 规范与 PRD 漂移 | UI-DESIGN-SPEC v2.6 写「已移除云端 OCR」，但 PRD v3.5 已恢复战报在线识别（FR-7），代码中设置页与导入页入口仍存在；docs/design/README 第 17 屏也应按 v3.5 保留 | 设计规范自相矛盾，是最典型的「规范散落」 |
| P0-8 | 空/加载态自绘 | EventListEmptyState.kt 自绘 48dp 裸图标 + 裸 Button；多个页面各自实现 | 同类状态长得不一样，细节失控 |

### 2.2 P1：影响页面质量的具体问题

- StatsMetricCell.kt:49-66：标签 bodySmall/tertiary、数字 label/secondary，**主次反了**，统计数字应最醒目。
- StatsViewSwitcher：三段选中块墨黑填充，视觉重量与页面数据不匹配。
- BackupStatusCard.kt:36-53：备份卡内通栏黑色主按钮，像警告条；备份过期没有状态图标与语气色。
- SettingsScreen.kt:329-335：设置行标题 bodyLarge/Normal，信息层级偏弱；32dp 灰底图标块重复 10 次，显脏。
- RosterList.kt:249-266：每行重复「成员」职位 chip，40 人列表出现 40 个无信息量标签；RoleChip 触控 <48dp。
- EventListItems.kt:186-225：联赛分组头同时用 accent 色文字 + accent chevron，两处强调；行本身无按压态。
- EventListSeasonRow.kt:92-107：进度条 track/fill 取错色（outlineVariant 不可见）。
- ImportInputPane.kt:107-128：解析主按钮无 loading；截图模式的 RecognitionStatusStrip 与「在线识别」次按钮是 PRD v3.5 FR-7.1 的有效入口，应保留并明确次按钮层级，不要误删。
- 17 处裸 IconButton（EventListScreen、StatsScreen、RosterScreen 等）没有统一视觉尺寸与语义。
- Type.kt 未定义 titleSmall，13+ 处组件引用回落默认 14sp Medium，字号体系不完整。
- docs/research/mobile-ui/README.md 提到旧色板 #F0EFE8 / #29332C，与当前 Color.kt 不一致；DesignTokenTest.kt:58 注释也引用旧色 #66705F / #F0EFE8。

### 2.3 规范碎片化清单

| 文件 | 现状 | 处理 |
|---|---|---|
| docs/UI-DESIGN-SPEC.md v2.6 | 1285 行，17 章，最完整；但色彩/按钮/标题栏/触控规则仍为 v2.x | **升级 v3.0**：改 token 表、按钮三级、底栏指示、chip 视觉高度、组件清单；删除 OCR 残留 |
| docs/design/README.md | IA v1 的 19 屏视觉稿说明；token 仍是旧蓝/旧灰；第 17 屏「云端识别」已失效 | 标注「历史视觉稿」；更新 token 与屏幕清单；删除云端识别条目 |
| docs/research/mobile-ui/README.md | 调研总结质量高，但引用旧色板与旧结论 | 修正旧色值引用；新增 v3.0 调研结论链接 |
| docs/UI重构-v2.0-报告.md / docs/UI-Design-System-验收报告.md | 历史报告 | 文件头加「历史文档，以 v3.0 为准」标记，不重写 |
| docs/界面切换流畅性-大厂调研与修改方案.md | 动效专项，仍可复用 | 保留；将动效 token 更新为 v3.0 值 |

**单一事实来源（SSOT）原则：** 颜色/字号/尺寸/动效的**代码值**以 core/ui/theme/ 为准；docs/UI-DESIGN-SPEC.md 只做人类可读镜像，每次 token 变更必须同批更新规范和 DesignTokenTest。任何页面不得自行定义设计值。

---

## 3. 设计方向：暖砂 · 墨玉

### 3.1 关键词

- **温润（Warm）**：页面底从冷灰改为暖砂纸色，降低蓝光感，长时间看不累。
- **克制（Restrained）**：主色仍是近黑墨色；强调色只留一个深墨玉，不用第二品牌色。
- **有回声（Responsive）**：按钮按下去有 0.98 缩放与状态层；底栏选中图标有浅玉色 pill；筛选切换有 160ms 颜色过渡。

### 3.2 色彩系统

**浅色主题**

| Token | 色值 | 用途 | 对比度 |
|---|---|---|---|
| Background | #F4F3EE | 页面底（暖砂纸） | 与白卡 1.111:1 |
| Surface | #FFFFFF | 卡片 / 列表 / 浮层 | 文字 17.16:1 |
| Surface Secondary | #EEECE6 | 嵌容器、标签底 | 与白卡 1.181:1 |
| Surface Elevated | #FFFFFF | Dialog / Sheet | — |
| Primary | #1A1C19 | filled 主操作、主标题 | 对白 17.16:1 |
| Primary Container | #E7E6DF | 主色低强调容器 | — |
| Text Primary | #1A1C19 | 主文字 | 15.44:1 / 17.16:1 / 14.52:1 |
| Text Secondary | #5A615B | 次文字 | 5.74 / 6.37 / 5.39 |
| Text Tertiary | #666D67 | 辅助文字 | 4.79 / 5.32 / 4.50 |
| Border | #DEDCD2 | 1px 描边 / 分隔线 | 对白 1.37:1 |
| Accent | #0E6B5B | 墨玉强调：选中、链接、进度 | 对白 6.42:1 |
| Accent Container | #DFF0EA | 选中底 / 浅玉容器 | — |
| On Accent Container | #0B5145 | 玉容器上的文字 | 7.81:1 |
| Success | #067647 | 成功 / 完成 | 容器内 6.86:1 |
| Warning | #B54708 | 提醒 / 待处理 | 容器内 6.86:1 |
| Error | #B42318 | 错误 / 危险 | 容器内 7.58:1 |
| Info | #175CD3 | 提示（仅状态） | 容器内 8.72:1 |
| Star | #B7791F | 星数（仅图形） | 对白 3.64:1 |
| Star Empty | #D9DDE3 | 空星 | — |

**深色主题**

| Token | 色值 | 用途 |
|---|---|---|
| Background | #0D100E | 页面底（暖黑） |
| Surface | #181C19 | 卡片 / 列表 |
| Surface Secondary | #222823 | 嵌容器 |
| Surface Elevated | #1B201C | 浮层 |
| Primary | #E8EAE4 | 深色下反相近白主操作 |
| Text Primary | #E8EAE4 | 主文字 |
| Text Secondary | #A5ADA6 | 次文字 |
| Text Tertiary | #939B94 | 辅助文字 |
| Border | #39413B | 描边 / 分隔线 |
| Accent | #6FD6C0 | 浅玉强调 |
| Accent Container | #12332C | 玉容器 |
| On Accent Container | #A5E8D9 | 玉容器文字 |
| Star | #F5B850 | 星数 |

**色彩使用规则（修订）**
1. 墨玉强调色一屏 ≤3 处、填充面积 ≤5%；不再把「选中」统一做成墨黑大填充。
2. Primary（墨色）只用于：每屏唯一 filled 主操作、页面主标题、少量关键数字。
3. outlineVariant 必须等于 border，保证白卡描边、分割线、未选中 chip 可见（深色同理）。
4. 语义色只做状态编码，且必须「色 + 图标 + 文字」三重编码。
5. 星数琥珀只用于星星图形，不用于正文或按钮。
6. 所有正文/辅助文字对 background / surface / surfaceSecondary 三层底 ≥4.5:1；白卡与页面底面差 ≥1.10:1。

### 3.3 字体系统

在现有 Type.kt 上补齐并微调：

| Style | 值 | 用途 |
|---|---|---|
| displayLarge | 32/40 Bold -0.6 | 极少数焦点数字 |
| headlineLarge | 26/34 SemiBold -0.4 | 页面大标题（赛季 Hero 等） |
| headlineMedium | **22/30 SemiBold -0.3** | **顶栏标题**（AppTopBar 统一使用） |
| titleLarge | 18/26 SemiBold -0.16 | 卡片主数字 / 区块标题 |
| titleMedium | 16/24 SemiBold | 列表主标题、卡片标题 |
| **titleSmall（新增）** | **14/20 Medium 0.1** | 设置行标题、紧凑列表标题、按钮上方标签 |
| bodyLarge | 16/24 Normal | 正文 |
| bodyMedium | 14/21 Normal | 次要正文 |
| bodySmall | 12/18 Normal 0.1 | 辅助说明、时间戳 |
| labelLarge | 14/20 Medium 0.1 | 按钮、chip、分段 |
| labelMedium | 12/16 Medium | 小标签 |
| labelSmall | 11/15 Medium 0.2 | 底栏标签、极辅信息 |

- 标题字重统一 SemiBold，不再用 Bold 压人；顶栏 22sp 是「页面身份」，卡片标题 16sp 是「模块身份」，正文 14–16sp 是「内容」。
- 数字继续使用 CocWarNumericStyles（tnum）；统计数字优先 title，标签 bodySmall。
- 中文行高保持 1.5 左右；不引入第三方字体。

### 3.4 尺寸、圆角、动效

| Token | v2.6 | v3.0 | 理由 |
|---|---|---|---|
| 顶栏高度 | 56dp | **56dp**（保持） | 紧凑但符合单手可达；M3 默认 64dp 偏松 |
| 按钮高度 | 48dp | 48dp | 触控红线 |
| Chip 视觉高度 | 26–48dp | **36dp 视觉 + 48dp 触控** | 解决「药丸笨重」 |
| 分段控件视觉高度 | 48dp | **36dp 视觉 + 48dp 触控** | 同上 |
| 底栏内容高 | 60dp | 60dp | 保持 |
| 底栏选中指示 | 无 | **44×26dp 玉色 pill + 图标 22dp** | 导航反馈 |
| 卡片圆角 | 16dp | 16dp | 保持 |
| 按钮圆角 | 胶囊 | 胶囊 | 保持品牌形状 |
| 输入框 | 12dp | 12dp | 保持 |
| 动效 fast | 150ms | 150ms | 状态色 |
| 新增 press | — | **100ms, scale 0.98** | 按压反馈 |
| 新增 state | — | **160ms** | chip/segmented 切换 |
| page | 300ms | **280ms** | 稍快、更利落 |
| tab | 100ms | **120ms** | 轻微淡变，不生硬 |

---

## 4. 组件级改造

| 组件 | 现状 | v3.0 目标 | 验收 |
|---|---|---|---|
| PrimaryButton | 墨玉胶囊、48dp、无按压 | 保留唯一 filled；加 press scale 0.98/100ms；loading 文案外置；KDoc 修正「圆角 8dp」错误 | 每屏最多 1 个；按下有缩放；loading 不可重复点 |
| SecondaryButton | 1px 描边胶囊 | 改 **tonal**：surfaceSecondary 底 + textPrimary 文字 + 无边框；按压 scale 同主按钮 | 与主按钮并排时层级明显但不抢 |
| ChoiceChip | 48dp 视觉、墨黑选中 | 36dp 视觉 + 48dp 触控；选中 accentContainer + onAccentContainer + 1px accent；未选中 surface + border；160ms 过渡 | 成员页筛选条从 72dp 降到约 56dp |
| SegmentedModeSwitcher | 48dp、墨黑选中 | 36dp 视觉；轨道 surfaceSecondary；选中 surface + border + textPrimary；未选中透明 | 导入页模式切换不再像黑色积木 |
| StatsViewSwitcher | M3 SegmentedButton、40dp 触控 | 改为统一轻量三段控件（同 Segmented 规则），48dp 触控 | 触控达 48dp，选中不压数据 |
| AppTopBar | 18sp 标题、裸 IconButton | 22sp headlineMedium；提供 AppTopBarAction（**48dp 触控 / 20dp 图标**） | 与规范 §6.3 一致 |
| AppBottomBar | 仅颜色/字重变化 | 选中项 icon pill（accentContainer + accent）；label accent + SemiBold；未选中 textTertiary；150ms | 一眼看出当前一级页 |
| SectionCard | outlineVariant 描边不可见 | 改用 LocalCocWarColors.border；16dp/1px/零阴影不变 | 白卡边界可见 |
| SectionHeader | titleMedium 16 Semibold | labelLarge 14 Medium textSecondary；副标题 bodySmall | 分组标题退后，内容前进 |
| EmptyState / ErrorState / LoadingState | 各页自绘 | 所有页面统一复用；空态 56dp 圆底图标 + 一句解释 + 一个动作 | 战报/统计/成员/导入空态一致 |
| SettingsRow | 32dp 灰块 + bodyLarge | 28dp 浅容器 + 18dp 图标；标题 **titleSmall 14sp Medium**；说明 bodySmall；chevron 18dp | 设置页更轻、更整 |
| BackupStatusCard | 通栏黑按钮 | 状态图标 + 语气色 + 标题 + 日期；按钮右对齐（不占满宽） | 不再像警告条 |
| StatsMetricCell | 标签 12sp tertiary、数字 12sp secondary | 标签 bodySmall textSecondary；数字 titleMedium/CocWarNumeric title textPrimary | 数字是视觉主角 |
| EventList 行 | 72dp、无按压、类型 chip | 行保留 ripple；类型 chip 中性化（不抢强调色）；分隔线 border | 列表更安静、点击有反馈 |
| RosterRow | 每行重复「成员」chip | 默认「成员」不显示；仅首领/副首领/长老显示小标签；RoleChip 48dp 触控 | 40 人列表降噪 |

---

## 5. 页面级改造清单

### 5.1 战报（EventList）
- 顶栏：22sp 标题；筛选、去截屏两个动作统一为 AppTopBarAction。
- 本月赛季行：去掉整条灰底块，改为 48dp 轻量单行（labelLarge 标题 + bodyMedium 进度 + 18dp chevron），不画进度条、不铺底色。
- 筛选：底部弹层保留；触发按钮与 ActiveFilterRow 用轻量 chip。
- 列表：行 72dp；WAR 行不显示类型 chip；点击有 scale/state；左滑删除保留；空态统一 EmptyState。
- 动效：tab 进入 120ms；详情推入 280ms。

### 5.2 统计（Stats）
- 顶栏：筛选/分享两个动作；标题 22sp。
- 视图切换：三段轻量控件，不抢数据。
- 数据卡：主数字 title/tnum textPrimary；标签 bodySmall textSecondary；一屏一个焦点数字。
- 逐场列表（v3.2）：标题行「编号 + 总星数 + ★ + 日期」，四格等宽指标左对齐，不显示战报名。
- 成员数据（v3.2）：列头「昵称 / 职位」+ 三格指标（出刀/参战、场均星、三星率）；未参战不放胶囊。
- PendingBanner：warning 容器 + 图标 + 文字。
- 空态：统一 EmptyState，给出「去导入」唯一动作。

### 5.3 成员（Roster）
- 筛选条：36dp 视觉 chip；只在首领/副首领/长老显示职位标签。
- 列表：头像 32dp、姓名 titleMedium、chevron 18dp；行高 56dp；点击态。
- 批量更新/添加保留在 More 菜单；顶栏动作 ≤2。

### 5.4 设置（Settings）
- 备份卡：状态图标 + 日期 + 右对齐小主按钮。
- 分组标题 14sp textSecondary；分组间距 24dp；行间 1px border 缩进 16dp。
- 保留「在线识别 Key」入口（PRD v3.5 FR-7.2），按 28dp 图标 / 14sp 标题统一；不要把在线识别当作已移除功能。
- 行图标容器 28dp；标题 bodyLarge Medium。

### 5.5 导入（Import）
- 顶栏标题 22sp；右侧「提示词」为 text 动作。
- 模式分段：36dp 视觉；主按钮唯一；「读取剪贴板」「选择 CSV」用 tonal 次级。
- 保留 recognition / onRecognize / RecognitionStatusStrip（PRD v3.5 FR-7.1）；它们必须作为分享主按钮下方的次按钮，断网/无 Key 时置灰并说明。
- 步骤条当前步用 accent 文字 + 小圆点，不用大色块。

### 5.6 全局
- 深色主题按新色板重算；所有卡片/文本/状态在深色下同样通过对比度。
- 触控：所有可点元素 ≥48dp；所有 clickable 带 role。
- 空/错误/加载：统一组件，禁止裸 spinner/裸 Button。
- 大字号（fontScale 1.3）：顶栏标题、按钮、底栏标签不裁切。

---

## 6. 设计规范整合与修订

### 6.1 文档层级（整理后）

1. **docs/UI-DESIGN-SPEC.md v3.0 — 唯一现行规范**：设计目标、token、组件、页面、交互、验收。
2. **docs/UI-优化方案-v3.0-暖砂墨玉.md（本文件）— 决策与实施计划**：为什么改、改什么、按什么顺序。
3. **docs/research/mobile-ui/ — 调研资料**：只作为依据，不直接约束实现；README 修正旧色值。
4. **docs/design/README.md — IA v1 历史视觉稿**：标注「历史」，保留并更新第 17 屏「在线识别 Key」（PRD v3.5 FR-7.2），token 明确标注过期。
5. **历史报告**（UI重构-v2.0-报告.md、UI-Design-System-验收报告.md）：只读归档，开头加「已被 v3.0 取代」。

### 6.2 规范中要修正的不合理/老套条款

| 旧条款 | 问题 | v3.0 修订 |
|---|---|---|
| 「选中态统一墨黑填充」 | 黑色面积过大，用户感觉按钮重 | 选中态改浅玉容器 + 玉色文字/边框；仅主按钮用墨玉 filled |
| 「按钮只有 filled / outlined 两级」 | 缺少中间层级，页面非黑即线 | 增加 tonal 次级；第三级用 text |
| 「Chip 高度 48dp」 | 视觉笨重，违背密度 | 视觉 36dp + 触控 48dp |
| 「底栏只靠颜色/字重」 | 选中不可见 | 加 icon pill 指示器 |
| 「页面底 #F2F3F5 / 蓝 #2563EB」 | 冷、通用、无品牌 | 暖砂 + 墨玉 |
| 「标题栏 22sp」但代码 18sp | 规范与实现漂移 | AppTopBar 强制 headlineMedium 22sp |
| 「README 有云端识别第 17 屏」 | 曾与 v2.5 冲突，但 PRD v3.5 已恢复在线识别 | 保留第 17 屏，更新为 v3.5 的「在线识别 Key」入口 |
| 「触控 44px」（README） | 与 spec 48dp 矛盾 | 统一 48dp |
| 「PrimaryButton 圆角 8dp」KDoc | 与胶囊实现矛盾 | 修正 KDoc |
| titleSmall 未定义 | 13+ 处回落，字号体系不完整 | 新增 titleSmall 14/20 Medium |

### 6.3 后续防漂移机制

- DesignTokenGuardTest 继续扫 feature 层；新增规则可考虑：禁止裸 IconButton（改为 AppTopBarAction / AppIconButton）。
- DesignTokenTest 更新注释中的旧色值；继续作为颜色对比度回归锁。
- 每次改 token：先改 Color.kt/Type.kt/Dimens.kt/Shape.kt/Motion.kt，再改本规范表格，再跑测试。
- 设计评审只看三件事：是否只有一个主操作、是否所有状态有三重编码、是否所有控件走 token。

---

## 7. 实施顺序

1. **Token 层**：Color.kt → Type.kt（titleSmall）→ Dimens（chipVisualHeight/icon container）→ Motion（press/state/page）。
2. **核心组件**：PrimaryButton、SecondaryButton、ChoiceChip、SegmentedModeSwitcher、StatsViewSwitcher、AppTopBar、AppBottomBar、SectionCard、SectionHeader、EmptyState。
3. **重点页面**：EventList、Stats、Roster、Settings、Import。
4. **规范整合**：UI-DESIGN-SPEC v3.0、design/README、research/README、历史报告标记。
5. **验证**：testDebugUnitTest（DesignTokenTest + DesignTokenGuardTest）→ assembleDebug → 模拟器截图（浅/深、空/内容）→ 目视检查。
6. **可选后续**：详情页、赛季页、身份页、备份冲突页的同一套组件回归。

---

## 8. 验收标准

- [x] 浅色/深色所有正文与辅助文字对三层底 ≥4.5:1；白卡与页面底 ≥1.10:1；border 对白 ≥1.3:1。
- [x] AppTopBar 标题 22sp；主要一级页与详情页已统一。
- [x] 主要页面每屏最多一个 filled 主按钮；PrimaryButton / SecondaryButton 已加 press scale；loading 态沿用既有禁用逻辑。
- [x] ChoiceChip / SegmentedModeSwitcher / 统计分段视觉高 ≤40dp，触控 ≥48dp；成员筛选条明显收紧。
- [x] 底栏五个一级页有 44×26dp 玉色 pill 选中指示；中心导入不参与选中。
- [x] 战报空/加载态已改为 EmptyState + LoadingState；统计/成员/设置/导入沿用共享状态组件。
- [x] 设置页保留「在线识别 Key」并按 FR-7.2 呈现；导入页保留「在线识别」次按钮，且不抢分享主按钮。
- [x] DesignTokenGuardTest / DesignTokenTest / 全量单测 / assembleDebug 均通过（2026-11-18）。
- [x] 已产出浅色 5 页 + 深色设置/统计截图；无白上白，黑色只剩每页一个主操作。

---

## 10. 实施记录（2026-11-18）

- **Token**：Color.kt 换为暖砂 / 墨玉色板；Type.kt 补 `titleSmall`；Dimens.kt 补 chip 36dp 视觉 / 48dp 触控、28dp 图标容器、44×26dp 底栏指示；Motion.kt 补 press 100ms / state 160ms，page 调 280ms、tab 120ms；Theme.kt 注入 `LocalCocWarMotion`。
- **组件**：新增 `PressScale.kt`；PrimaryButton / SecondaryButton 加按压缩放，SecondaryButton 改 tonal；ChoiceChip / SegmentedModeSwitcher 改轻量视觉；AppTopBar 标题 22sp + AppTopBarAction（48dp 触控 / 20dp 图标，ImageVector + Painter 双入口）；AppBottomBar 加玉色选中 pill；SectionCard / SectionDivider 改用可见 border；SectionHeader 降为 labelLarge 次要色；EmptyState 支持第二个出路；LoadingState 页面级 32dp 墨玉指示。
- **页面**：战报列表行/赛季行中性化，空态/加载态统一；统计三段轻量切换，统计指标主次修正；成员默认「成员」chip 隐藏，头像 28dp、chevron 18dp、职位 chip 48dp 触控；设置行 28dp 图标 / titleSmall / 分组 24dp / 备份按钮右对齐；导入页次按钮 tonal、主按钮唯一；保留 PRD v3.5 的「在线识别」入口与 Key 配置。
- **验证**：`./gradlew :app:testDebugUnitTest --offline --console=plain` BUILD SUCCESSFUL（含 DesignTokenTest / DesignTokenGuardTest）；`./gradlew :app:assembleDebug --offline --console=plain` BUILD SUCCESSFUL；APK 已安装到 emulator-5554 并截图。
- **截图**：`docs/screenshots/audit-2026-11/v3-wars-final.png`、`v3-stats-content.png`、`v3-roster-content.png`、`v3-settings-final.png`、`v3-import-final.png`；深色见 `v3-settings-dark.png`、`v3-stats-dark.png`。
- **已知环境事实**：模拟器冷启动首帧约 24–34s（logcat Displayed +24s~+34s），不是应用 UI 回归；设置页首屏最后一张卡需滚动才能完整看到。
- **未逐页迁移**：详情、赛季、身份、备份冲突等二级页沿用同一套 token/组件，自动获得底色、按钮、边框、字号的改善；未做逐页个性化重排。

### 10.1 v3.1 精修记录（2026-11-18）

- **组件**：PrimaryButton 改 `secondary`/墨玉填充；ConfirmDialog 非危险确认同步；AppTopBar/AppBottomBar 容器改 `background`，标题/图标用 `onBackground`；AppBottomBar 保留 1px `border` 分隔线。
- **战报列表**：EventListRows 改 LazyColumn + 8dp 间隔、页面水平缩进；SwipeToDismissBox 外层加 `clip(shapes.card)` + `border`，行内白卡 16dp 圆角；删除行间 SectionDivider。
- **本月赛季行**：重写为 48dp 最小触控行，单行「本月赛季」+ 进度/空文案 + 18dp chevron，删除灰底、两行说明与 4dp 进度条；EventListScreen 删除上下两条 SectionDivider。
- **详情页**：EventDetailBody 顺序改为 header → stats → 条件 pending → empty-attackers → members → export。
- **测试**：DesignTokenTest 新增浅/深 `onSecondary/secondary` WCAG AA 断言。
- **验证**：`:app:compileDebugKotlin :app:testDebugUnitTest` BUILD SUCCESSFUL（54 tasks，DesignTokenTest / DesignTokenGuardTest 全绿）；`:app:assembleDebug` BUILD SUCCESSFUL，APK 38,130,443 bytes；已安装 MuMu（Android 15 / 720×1280@320dpi）实机目视检查。
- **截图**：`docs/screenshots/audit-2026-11/mumu-v31-wars.png`（浅色战报首屏）、`mumu-v31-settings.png` / `mumu-v31-settings-bottom.png`（浅色设置）、`mumu-v31-detail.png` / `mumu-v31-detail-2.png`（详情与空刀公示）、`mumu-v31-settings-dark-top.png` / `mumu-v31-settings-dark2.png`（深色设置）。

### 10.2 v3.2 列表改版记录（2026-11-19）

- **统计逐场**：`StatsOverviewView.kt` 重写「编号 + 总星数 + 单颗星 + 日期」标题行 + 四格指标行；不显示战报名，整行可点进详情，`onClickLabel` 带场次号。
- **统计成员**：`StatsMembersView.kt` 重写「昵称 + 职位」两列 + 三格指标；签名改为 `StatsMembersView(data: MemberDataView)`，`eventCount` 传参删除；未参战不再显示胶囊。
- **指标格**：`StatsMetricCell.kt` 改为左对齐（标签 `bodySmall` / 值 `CocWarNumericStyles.title`），保留「标签：值」的无障碍语义。
- **详情成员表**：`EventDetailMemberTable.kt` 表头改「序号 / 昵称 / 职位」；行内左侧竖排 `AttackLine`（第一次 / 第二次进攻 + 摧毁率 + 关系箭头，空刀显「空刀」），右侧大号星数；每刀仍是独立 48dp 点击区。
- **Token / 文案**：`Dimens.kt` 新增 `attackLabelWidth = 72.dp`、`attackPercentWidth = 48.dp`；`strings_stats.xml` 新增列头与「出刀/参战」等 4 条；`strings_eventdetail.xml` 列头改序号 / 昵称 / 职位并删旧 `eventdetail_column_stars`。
- **测试**：`StatsContentTest` 总览断言改「01 / 02」，成员断言改 `contentDescription("出刀/参战：—")`。
- **验证**：`:app:testDebugUnitTest` BUILD SUCCESSFUL（1334 tests / 1 skipped = Windows 已知的 FileProvider 平台差异）；`:app:assembleDebug` BUILD SUCCESSFUL，APK 38,132,715 B。
- **实机验收（MuMu / Android 15 / 1080×1920@480dpi = 360dp）**：三页截图见 `docs/screenshots/audit-2026-11/v32-*.png`；`wm size 960x1920`（= 320dp）下四格 / 三格 / 两刀均完整显示，无横向溢出、无省略号截断。

## 9. 风险与取舍

- **暖色底可能让部分截图显得偏黄**：通过把背景控制到 #F4F3EE（低饱和）与白卡对比 1.111:1，避免明显黄；数据页仍以白为主。
- **墨玉强调色与成功绿可能混淆**：成功只出现在状态 chip/图标且永远带文字，不做大面积填充；强调色只用于选中/链接/进度。
- **M3 1.3.2 不支持 M3E 组件**：不引入新依赖，所有「Expressive」只借原则（tonal、state layer、短动效），不借组件。
- **改动面大**：先做 token + 核心组件，页面按优先级迁移；未迁移页面因组件统一自动获得部分改善，不强行一次改完。
