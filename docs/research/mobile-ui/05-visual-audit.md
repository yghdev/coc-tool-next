# 05 · 视觉一致性只读审查（v2.0 中性白 · 大厂风）

> 审查日期：2026-11-06 · 方式：**只读**（grep / read，未跑 gradle、未改任何源码）
> 基线：`docs/UI-DESIGN-SPEC.md`（文件头写 **v2.0**，但正文已含 v2.1 期新增的 §4.1.1 行高/分隔线、§4.1.2 统计筛选、§6.1 72dp 底栏、§10.3.1 左滑删除、§11 深色层级；任务书称 v2.1，本审查以**文件实际条款**为准）§2.2 / §3 / §4 / §6 / §8 / §10 / §15 / §16；`docs/research/mobile-ui/README.md` §5 的 U-01～U-22 准则。
> 范围：`app/src/main/java/com/cocwar/next/` 全部 317 个 Kotlin 文件（feature 层 21,611 行），重点 `feature/` 与 `core/ui/`。
> **口径**：下文「确定违反」= 有明确 token/组件条款或可执行 grep 证据；「审美建议」单列，一律不计入缺陷、不计入严重度统计。

---

## 0. 结论 + 严重度统计

v2.0 换向已完成且质量较高：**裸 `Card(` = 0**、**`RoundedCornerShape(N.dp)` 只在 `Shape.kt`**、**feature 层 `fontSize` / `Color(0x…)` / `letterSpacing` / 裸 `TopAppBar` = 0**、**`animate*` / `Haptic` = 0**、星数琥珀只在 `StarRating` 图形层、5 槽底栏与「最多两层卡片」主体成立。剩余问题集中在**少数页面的语义色当装饰用、组件白名单外的自绘状态/行实现、以及「卡片间距 12dp / 区块 24dp」被普遍写成 12dp**。

| 严重度 | 条数 | 含义 |
| --- | --- | --- |
| **P0 破坏规范** | **1** | 语义色大面积装饰 + 一屏彩色次数破例（GuideScreen 序号徽标） |
| **P1 应修** | **7** | 确定违反且影响一致性：区块间距、数字三件套、自绘空/加载态、成功反馈三形态、可逆操作弹窗、白名单内自绘弹窗、零动效 |
| **P2 打磨** | **8** | 有条款依据但影响面小：语义色图标底、Selected 取色、primary 非 filled 用途、裸 dp、死 import、隐式字号档、单位混排、5 簇重复组件 |
| **P3 观察** | **3** | 需真机/现场复核或属规范空白，不判缺陷 |
| 合计 | **19 条**（VA-01～VA-19） | 另有 6 条纯审美建议列在 §9，不计入 |

**最严重 3 条**：VA-01（使用说明页 35 个彩色徽标 + warning 整块装饰）、VA-13（战报列表空/加载态自绘，绕过公共三态）、VA-15（云端隐私/重复导入等可逆操作误用 `ConfirmDialog`）。

**统计口径说明**：「一屏彩色 ≤3」按 §2.2 规则 1 + 调研 U-01 计数；蓝色 `accent`/`accentContainer` 与语义容器底均计入「彩色出现」。逐屏静态清点：首页 0、战报列表 2（联赛分组头文字+图标）、统计总览 1（进度环）、赛季 Hero 1（进度环）、身份管理 3（TabRow 三处）、导入预览页 1～3（步骤条 + StatusChip）、**使用说明页 ≥35（确定破例）**。云端设置编辑页 grep 到 4～8 处 `accent` 取色，但焦点/游标/开关态互斥且随开关数量变化，**静态计数不足以判定破例**（VA-05 待真机复核）。星数琥珀：`grep -rn "colors.star"` 只命中 `core/ui/components/StarRating.kt:80`（Canvas 绘制），**符合 §2.2 规则 6**。

---

## 1. 色彩纪律（§2.2 / §15.8 / U-01）

### VA-01 · P0 · `feature/guide/GuideScreen.kt:118-136, 203-223` · 确定违反
- **现象**：使用说明页每个步骤行都有一个 24dp 圆形徽标，普通区块 `accentContainer` 底 + `onAccentContainer` 数字，「已知局限」区块额外把整块内容放进 `warningContainer` 的 `Surface`、并把全部正文/词条改成 `onWarningContainer`。`GuideContent` 共 **7 个 section / 35 个 `GuideEntry`**，一屏滚动可见彩色徽标远超 3 处。
- **冲突**：§2.2 规则 1「一个强调色…一屏出现 ≤ 3 处」、规则 3「语义色只做数据/状态编码，**不做装饰**」；§15.8「高频使用金色、红色、荧光色」（warning 容器属高频提醒色）；调研 U-01「禁止用于容器底、图标底、装饰」。序号徽标是纯装饰，不是选中态/链接/进度/焦点，也不是状态数据。
- **建议修法**：`GuideStepBadge` 改 `colors.surfaceSecondary` 底 + `colors.textSecondary` 数字（`shapes.circle` 保留）；「已知局限」的第二层容器改 `InsetContainer`（`surfaceSecondary`），语义只保留一个 `StatusChip(tone = StatusTone.Warning)` 放在 `SectionCard` 的 `trailing` 槽，正文回到 `textPrimary`/`textSecondary`。这样彩色降为每屏 ≤1。
- **证据**：
  ```
  GuideScreen.kt:213  color = if (highlight) colors.onWarningContainer else colors.accentContainer
  GuideScreen.kt:221  color = if (highlight) colors.warningContainer else colors.onAccentContainer
  GuideScreen.kt:121  color = colors.warningContainer   // 整个容器底
  GuideScreen.kt:183  color = if (highlight) colors.onWarningContainer else colors.textSecondary
  $ grep -c 'GuideEntry\.' domain/guide/GuideContent.kt  → 35
  ```

### VA-02 · P2 · `feature/cloudsettings/CloudSettingsRows.kt:117` · 确定违反（局部）
- **现象**：`CloudSettingsIconBox` 的删除行用 `errorContainer` 填 32dp 图标容器底。语义色进了「图标底」，且该行同时有 `colors.error` 文字与图标，属重复编码。
- **冲突**：§2.2 规则 3「语义色只做数据/状态编码，不做装饰」、U-01 禁止「图标底」。对比合法用例：`feature/backup/BackupMessages.kt:99` 的 `errorContainer` 是**错误头部条**，`RosterList.kt:138` / `EventListItems.kt:150` 是滑动删除背景（§10.3.1 明确允许）。
- **建议修法**：`danger` 分支图标容器仍用 `colors.surfaceSecondary`，只保留文字与图标 `colors.error`（形状/文字已双重编码）。
- **证据**：`CloudSettingsRows.kt:117 color = if (danger) colors.errorContainer else colors.surfaceSecondary`；调用点 `CloudProfileEditorBlocks.kt:182-186 danger = true`。

### VA-03 · P2 · `core/ui/components/StatusChip.kt:101-104` · 确定违反（弱）
- **现象**：`StatusTone.Selected` 复用 M3 `primaryContainer`/`onPrimaryContainer`。§2.2 把「选中态」划给唯一强调色 `accent`，而 `Color.kt:212` 的 `secondary = accent` 才是对的取色源；当前「选中」呈现为中性灰而非蓝，与 `IdentityScreen.kt:190` 的 `accent` 选中态不一致。
- **冲突**：§2.2 规则 1「蓝色只用于选中态…」、§9「Selected 状态应当清晰」。
- **建议修法**：`Selected -> ChipPalette(colors.accentContainer, colors.onAccentContainer)`，与 `ImportStepTrail.kt:95` 一致。
- **证据**：`grep -rn 'StatusTone.Selected'` → `RosterList.kt:251`、`ImportRowCard.kt:135` 两处业务调用。

### VA-04 · P2 · `core/ui/components/LoadingState.kt:68`、`MonthPickerDialog.kt:135,155`、`ScreenshotToolsScreen.kt:177` · 确定违反（词法）
- **现象**：`colorScheme.primary`（墨黑 #0F1419 / 深色近白）被用作进度指示器着色、Dialog 关闭按钮文字、以及「截屏测试结果」文字色；`primaryContainer` 被用作月份选中格底。按 v2.0，`primary` 是「filled 主操作/主标题」角色，且唯一强调色应是 `accent`。
- **冲突**：§2.2 规则 2「主色只用于 filled 主操作与主标题」；任务书要求排查「仍把 primary 当彩色强调」。`colorScheme.secondary` / `tertiary` 全项目 **0 引用**（`Color.kt:212,216` 只是映射，未被业务取用），这方面**没有回潮**，可放心。
- **建议修法**：进度环/进度指示改 `colors.accent`；Dialog 文字按钮改 `colors.accent`；测试结果改 `textPrimary`/`textSecondary`（成功/失败若需编码走 `StatusChip`）；`MonthPickerDialog` 选中格改 `colors.accentContainer` + `colors.onAccentContainer`，与 `StatusTone.Selected` 一起收敛。
- **证据**：
  ```
  $ grep -rn 'colorScheme\.(primary|secondary|tertiary)' app/src/main/java/com/cocwar/next
  → PrimaryButton.kt:58 / SecondaryButton.kt:56,63 / AppBottomBar.kt:183（合法 filled/主色）
  → LoadingState.kt:68 / MonthPickerDialog.kt:135,155 / ScreenshotToolsScreen.kt:177（非 filled 用途）
  $ grep -rn 'colorScheme\.(secondary|tertiary)' app/src/main/java/com/cocwar/next  → 无输出
  ```

### VA-05 · P3 观察 · 一屏彩色计数 · 待确认
- 云端 OCR 编辑页 `CloudSettingsComponents.kt:121,124,255,256` 的 `focusedBorderColor` / `cursorColor` / `checkedTrackColor` / `checkedBorderColor` 全部 `accent`，加上 `IdentityMemberTab.kt:105,107` 与 `IdentityScreen.kt:185,190,198`。静态 grep 单文件最多 4 处，**但因开关数量、焦点态是运行时态，是否「一屏 >3」需真机截图确认**，不判确定违反。若确认超标，优先把 `checkedTrackColor` 保留 `accent`、其余焦点色降为 `outline` 或 `textSecondary`。

---

## 2. 卡片最多两层（§4.4 / §15.1, 15.5, 15.7）

全量清点：`grep -rn "SectionCard(\|InsetContainer(\|Surface(\|Card("` → feature 层 **42 处 `SectionCard(`**、**0 处裸 `Card(`**、**22 处 `Surface(`**、`InsetContainer(` 在业务代码 **0 调用**（仅 `SectionCard.kt:99` 定义 + `SectionCardPreviews.kt:67` 预览）。

**结论：未发现 `SectionCard` 里再套 `SectionCard`、未发现卡内再包白卡、未发现用 `shapes.card` 的 `Surface` 冒充卡片**（`grep -rn 'shapes\.card\b' feature/` 无输出）。22 处 `Surface` 逐条归类：

| 用途 | 处数 | 判定 |
| --- | --- | --- |
| `errorContainer` 头部条（`ImportMessages.kt:83`、`BackupMessages.kt:99`、`BackupImportPreviewPane.kt:127`） | 3 | ✅ 合法（任务书明确） |
| 成功/提示条（`ImportMessages.kt:125`、`StatsEmptyStates.kt:131`、`EventDetailHeader.kt:246`、`IdentityPendingTab.kt:109`、`GuideScreen.kt:118`） | 5 | 形态合法，**着色见 VA-01** |
| 页面底 / 固定动作条底色（`ImportPreviewPane.kt:204`、`BackupImportPreviewPane.kt:224`、`CloudProfileEditorPage.kt:255`） | 3 | ✅ 合法（背景，非卡片） |
| 全屏遮罩 + 浮层（4 处 cloud overlay） | 4 | ✅ 合法（`cardEmphasis` 浮层） |
| 原图缩略图 / 全屏查看（`ImportSourceImages.kt:101,162`） | 2 | ✅ 合法（图片容器） |
| 卡内二级容器（`EventDetailMemberTable.kt:269` 进攻槽、`RosterDialogs.kt:68`、`RosterBatchUpdateDialog.kt:78`、`PromptDialog.kt:72`） | 4 | ✅ 合法第二层（`inset` 圆角） |
| Dialog 容器（`RosterBatchUpdateDialog.kt:78` 已计） | — | ✅ |

- **逐行卡片回潮**：`ImportRowCard.kt` / `BackupConflictCard.kt` 名字仍带 `Card`，但实现已是「无卡 `Row` + 外层 `SectionDivider`」（`ImportPreviewPane.kt:153-160`、`BackupImportPreviewPane.kt:199-207`），**没有回潮**，仅命名遗留（P3，不建议为改名单独改代码）。
- **每屏白卡 ≤4**：`DataManagementOverviewPane.kt:59-63` 定义 **5 张 `SectionCard`**（+ 可能的提醒 Banner 第 6 张），`BackupImportPreviewPane.kt` 最多 4 张 + 失败卡。§4.4 写「**建议** ≤ 4」，§15.7 禁的是「无意义 KPI 卡片平铺」。这 5 张是备份范围/本机数据/传输/占用/CSV 五个真实分组、各有内容，属**审美建议而非缺陷**（见 §9-A1）。

### VA-06 · P1 · `feature/backup/DataManagementOverviewPane.kt:54`、`ImportPreviewPane.kt:67`、`ImportInputPane.kt:66`、`BackupImportPreviewPane.kt:57`、`GuideScreen.kt:99`、`EventDetailScreen.kt:239`、`SeasonScreen.kt:160`、`StatsOverviewView.kt:64`、`StatsMembersView.kt:66` · 确定违反
- **现象**：所有页面的**区块之间**统一用 `Arrangement.spacedBy(spacing.x3)`（12dp），而 §4.4 明确「卡片之间间距 **12dp**，区块之间 **24dp**」；调研 U-13「区块间距 ≥ 行距 2 倍」。全项目只有 `SettingsScreen.kt:124`、`CloudSettingsOverview.kt:42`、`CloudProfileEditorPage.kt:65` 等少数页面用 `spacing.x6`（24dp），首页用 `Spacer(x5)` + `Spacer(x6)` 手工分段。
- **冲突**：§4.4 卡片/区块间距；§15.9「不同页面各自定义…间距」（事实上有两套做法）；调研 U-13。
- **建议修法**：在 `LocalSpacing` 增加语义别名（如 `cardGap = x3` / `sectionGap = x6`），或统一把 `LazyColumn`/`Column` 的 `verticalArrangement` 由 `spacedBy(x3)` 改为按内容类型分段：同一 `SectionCard` 内用 `x3`，页面级 `item` 之间用 `x6`。**不建议**新引入 `9.dp` 之类数值——`LocalSpacing` 七档（4/8/12/16/20/24/32/40）本身完整，问题在「哪一档用在哪个层级」。
- **证据**：`grep -rn 'Arrangement.spacedBy(spacing.x[36])' feature/` → `x3` 命中 30+ 处、`x6` 仅 3 处，且 `x3` 多用于页面级 `LazyColumn` 的 `verticalArrangement`。

### VA-07 · P2 · `feature/imports/PromptDialog.kt:43,83`、`FuzzyConfirmDialog.kt:50`、`EventDetailEditDialogs.kt:73`、`EventDetailMemberTable.kt:353,356`、`EventDetailStatsCard.kt:157`、`StatsOverviewView.kt:240` · 确定违反
- **现象**：feature 层残留 **8 个裸 `dp` 字面量**：`10.dp`（不在七档内）、`360.dp` / `420.dp` / `280.dp`（弹层最大高）、`28/24/56/24.dp`（数字列最小宽）。`DesignTokenGuardTest` 只禁圆角/字号/色值/裸顶栏/中文文案，**不覆盖裸 dp 间距**（测试注释明确「不禁止 dp 本身」），所以守卫全绿不等于这条合规。
- **冲突**：§15.14「页面里硬编码颜色、字号、**圆角、间距**」；`Dimens.kt:11-12` 注释「不写 `padding(13.dp)` 这类魔法数字」。`10.dp` 明确在七档外。
- **建议修法**：`10.dp` → `spacing.x3`（12dp）或 `spacing.x2`；`360/420/280.dp` 与列宽常量提成 `CocWarSizes` 的新槽（如 `dialogMaxHeight`、`rankColumnMinWidth`），或在 `Dimens.kt` 加语义常量，让 feature 层零裸 dp；同步给 `DesignTokenGuardTest` 补一条 `\b\d+\.dp` 扫描。
- **证据**：`grep -rnE '[0-9]+\.dp\b' feature/` → 8 行，逐行如上。

### VA-08 · P2 · `core/ui/components/MonthPickerDialog.kt:11` · 确定违反（死代码）
- **现象**：`import androidx.compose.foundation.shape.RoundedCornerShape` 未被使用（本文件全部圆角走 `LocalCocWarShapes`），但 §15.14 / §4.3 要求「圆角只来自 token」，留着未用 import 容易诱导后续回潮。
- **建议修法**：删除该 import（无行为变化）。
- **证据**：`grep -n 'RoundedCornerShape' MonthPickerDialog.kt` → 仅第 11 行 import。

### VA-09 · P3 观察 · 胶囊与输入框圆角混用 · 待确认
- `ImportSourceImages.kt:102` 的**原图缩略图**用 `shapes.button`（胶囊 50%），而 §4.3 胶囊只给「标签 / Chip / 按钮」；图片缩略图更接近「卡内嵌容器」应为 `shapes.inset`（12dp）。同一文件 `ScreenshotGalleryScreen` 用的是 `inset`（`UI重构-v2.0-报告.md §5`）。但缩略图是 80×56dp 的近方形，50% 圆角视觉接近圆角矩形，**是否算「冒充胶囊」需目视确认**，列 P3。同理 `EventDetailHeader.kt:206` 的日期可点区用 `shapes.tag`（胶囊）做点击裁切，形态上接近 Chip，可接受。

---

## 3. 排版层级（§3.2 / §15.14 / U-06, U-09）

- **字距**：`grep -rn 'letterSpacing' feature/` → **0 命中**；全部 11 档在 `Type.kt:17-95` 定义（display -0.6 / headlineLarge -0.4 / headlineMedium -0.3 / titleLarge -0.16 / 小字号 +0.1~0.2）。**符合「feature 层 letterSpacing 应为 0 / 只在 Type.kt 定义」**。
- **`fontWeight` 硬编码**：全项目仅 `AppBottomBar.kt:153,197` 两处 `FontWeight.SemiBold/Medium`，用于 5 槽导航选中态；§6.1 明确「选中 = SemiBold，未选中 = Medium」，属**规范明文授权**，不判违反。
- **`fontSize`**：feature 层 0；`Type.kt` 是唯一定义处 ✅。
- **同一页面字号档**：按 `MaterialTheme.typography.*` 单文件去重统计，**只有 2 个文件达到 5 档**：`StatsMemberBreakdownDialog.kt`、`IdentityDangerDialogs.kt`（且是弹层，跨「标题/正文/标签/数字」）。绝大多数页面 3～4 档。调研 U-06 建议「一屏 ≤3 档」，但 §3.2 正文写「一页通常 4～5 个层级即可」——**两处口径不一致**，故不判缺陷，列 P3 建议统一文档措辞。
- **用缩小字号表达次要**：`GuideScreen.kt:189,194` 词条用 `titleSmall`(14sp) + `bodySmall`(12sp) + `textTertiary`，把「次要」同时交给字号和灰度，属 §3.2 + U-06 允许的常规做法；未发现「只缩字号不降灰度」的极端页。

### VA-10 · P2 · `Type.kt` 未定义 `titleSmall` / `labelMedium` 的 `CocWarNumericStyles` 对应档 · 确定违反（弱）
- **现象**：feature 层用了 **9 次 `typography.titleSmall`**（M3 默认档，未在本项目 `Type.kt` 显式定义）、**2 次 `labelMedium`**。`Type.kt:12` 注释声称「字号/字重/行高只在本文件定义」，但这 11 档落到 M3 默认值，字距也是 M3 的 0，绕过了本项目 `letterSpacing` token 表（§3.2「字距只在 `Type.kt` 定义」）。
- **冲突**：§3.2 字距表 + §14.1「所有颜色…通过统一 Design Token」的同源精神；§15.9「不同页面各自定义…」的变体（未定义档 = 隐式自定义）。
- **建议修法**：把 `titleSmall`（14sp / Medium / letterSpacing 0）与 `labelMedium` 显式写进 `CocWarToolTypography` 并补 `DesignTokenTest` 断言；或把 9 处 `titleSmall` 统一替换为 `titleMedium`/`bodyLarge`。
- **证据**：`grep -rnoE 'typography\.[a-zA-Z]+' feature/ | sed … | sort | uniq -c` → `titleSmall 9`、`labelMedium 2`；`grep -n 'titleSmall\|labelMedium' core/ui/theme/Type.kt` → 无输出。

---

## 4. 数字对齐（§3.3 / §16 / U-08）

`grep -rn "CocWarNumericStyles|textAlign = TextAlign.End|widthIn"` → 68 命中。**等宽 + 右对齐 + 固定列宽三件套**：

| 位置 | 等宽 | 右对齐 | 固定列宽 | 判定 |
| --- | --- | --- | --- | --- |
| `EventDetailStatsCard.kt:143-148` | ✅ `body` | ✅ `End` | ✅ `widthIn(min=56.dp)` | ✅ 三件套齐 |
| `EventDetailMemberTable.kt:104,121,155,196` | ✅ | ✅ | ✅ `28/24.dp` | ✅ 三件套齐（表头也对齐） |
| `StatsOverviewView.kt:179-183` | ✅ | ❌ | ✅ `24.dp` | ⚠️ 见 VA-11 |
| `StatsMetricCell.kt:55,59` / `SeasonMembers.kt:136,140` | ✅ | ✅ `End` | ❌ 靠 `Modifier.weight(1f)` 等分 | ⚠️ 见 VA-11 |
| `EventListItems.kt:317-325` | ✅ `title` | ✅ `End` | ❌ | ⚠️ 见 VA-11 |
| `HomeScreen.kt:254-256` | ✅ `title` | ✅ `End` | ❌ | ⚠️ 见 VA-11 |
| `DataManagementOverviewPane.kt:217-220`（`StorageUsageRow`） | ✅ `body` | ❌ | ❌ | ⚠️ 见 VA-11 |

### VA-11 · P1 · 上表 5 类位置 · 确定违反
- **现象**：§16 明文验收「数字是否**等宽 + 右对齐 + 固定列宽**」、调研 U-08「缺任一条，等宽数字就没有意义（现状：tnum 已有，列宽未固定）」。当前仅 `EventDetailStatsCard` 与 `EventDetailMemberTable` 完整；`StatsOverviewView` 的逐场编号缺 `TextAlign.End`；`StatsMetricCell` / `SeasonMembers.MemberMetric` / `EventListStarsResult` / `HomeScreen.CountRow` / `StorageUsageRow` 缺右对齐或固定列宽，靠 `weight(1f)` / `SpaceBetween` 近似对齐，多行数值（如 `100.0%` vs `0`）右缘会随字体缩放漂移。
- **建议修法**：抽一个公共 `NumericValue(text, style, minWidth)` 薄封装（**满足 §8「≥2 页复用 + 浅/深 Preview + 测试」**：现有 5+ 页复用），内部固定 `CocWarNumericStyles` + `TextAlign.End` + `widthIn(min = sizes.*ColumnMinWidth)`；把 `56/28/24.dp` 三个散落常量收进 `CocWarSizes`。`StorageUsageRow` 的数值改 `End` 对齐并给 `widthIn`。
- **证据**：`grep -rn 'textAlign = TextAlign.End' feature/` 仅 12 处，而 `CocWarNumericStyles` 使用 24 处；`grep -rn 'widthIn' feature/` 仅 4 个文件。

### VA-12 · P2 · 单位与数字混排未弱化 · 确定违反（局部）
- **现象**：`strings_imports.xml:47 <string name="imports_stars">%1$d 星</string>`、`strings_season.xml:31 总星 %1$d / %2$d`、`strings_backup.xml:53 …%3$d 星 · %4$d 人`，把单位与数字拼进**同一个 `Text` 且同一个 style**；`StatsFormat.formatRatio` 产出 `100.0%` 也整体走 `CocWarNumericStyles`。§3.3「数字与单位之间留出适当间距 / 不要让数字和中文标签挤在一起」要求单位弱化。
- **对照已做对**：`EventListItems.kt:315-326` 把 `星` 拆成独立 `labelSmall` + `textTertiary` 的第二行；`StatItem.kt:80-86` 用 `Spacer(width = x1)` + `bodySmall/textSecondary` 的单位；`EventDetailFormat` 的 `100.0%` 至少在 `StatsMetricCell` 里被「值不带单位」注释规避（`StatsMetricCell.kt:25`）。三种做法并存 = §15.9 的不一致。
- **建议修法**：统一走 `StatItem` 的 `unit` 参数（或 `VA-11` 的 `NumericValue` 增加 `unit` 槽：`bodySmall` + `textSecondary`）；`imports_stars` / `season_round_stars` 等字符串改为只含数字，单位单独渲染。
- **证据**：`grep -rn '星\|%' app/src/main/res/values/*.xml` 命中含 `%d 星` 的模板串；`EventListItems.kt:321-326` 为正确范例。

---

## 5. 状态与反馈（§9 / §10 / §16 / U-18, U-19）

### VA-13 · P1 · `feature/eventlist/EventListEmptyState.kt:33-49, 56-140` · 确定违反
- **现象**：战报列表页**自绘** `EventListLoading()`（`CircularProgressIndicator` + `Text`）与 `EventListEmptyStateView()`（Icon + title + description + 裸 `Button`/`OutlinedButton`），并在 `EventListScreen.kt:144-145` 实际调用；未用 `LoadingState` / `EmptyState`。裸 `Button` 绕过了 `PrimaryButton`（胶囊 + `shapes.button`），圆角与全站不一致。
- **冲突**：§8 组件清单 + §9「每个重要页面…Loading/Empty/Error 用统一组件」、§15.9「不同页面各自定义按钮、标签、圆角」、AGENTS.md §5「空/加载/错误状态用统一组件」。
- **建议修法**：`EventListLoading()` 整段替换为 `LoadingState(message = …)`；`EventListEmptyStateView` 改为 `EmptyState(title, description, icon, actionLabel, onAction)`，三类空态的第二动作（切换月份/切换类型）用 `SecondaryButton` 或 `EmptyState` 扩展一个可选 `secondaryAction` 槽。**注意**：改 `EmptyState` 属公共组件变更，需补浅/深 Preview + 测试（§8）。
- **证据**：
  ```
  EventListEmptyState.kt:41  CircularProgressIndicator()
  EventListEmptyState.kt:114 Button(onClick = onImport)
  EventListEmptyState.kt:120 Button(...) / :123 OutlinedButton(...)
  $ grep -rn 'EventListLoading()\|EventListEmptyStateView(' feature/eventlist  → EventListScreen.kt:144,145
  ```
  其余页面（stats/season/roster/identity/gallery/cloudsettings/home/eventdetail）均正确复用三态 ✅。

### VA-14 · P1 · `feature/imports/ImportMessages.kt:119-138`、`backup/BackupMessages.kt:87-121`、`imports/PromptDialog.kt:58-65`、`cloudsettings/CloudProfileEditorBlocks.kt:80`、`stats/StatsEmptyStates.kt:131`、`eventdetail/EventDetailHeader.kt:246` · 确定违反
- **现象**：成功反馈有**三种互不一致的形态**：① `ImportSuccessStrip` 自绘 `successContainer` 整条（`ImportMessages.kt:125-137`）；② `BackupMessages` 用 `ImportFailureCard` 同款「白卡 + errorContainer 头部」，但备份**成功**走整页 `BackupPage.Result`；③ 其余页面成功走 Snackbar。加载反馈除公共 `LoadingState` 外还有 3 处自绘 `CircularProgressIndicator`（`PromptDialog.kt:60`、`CloudProfileEditorBlocks.kt:80`、`PrimaryButton` 内合法）。
- **冲突**：§9「Success：简单操作可以使用 Snackbar」、§15.9「不同页面各自定义…」、调研 U-19「操作 → Snackbar + 重试」。规范**没有**「整卡/整条染色」这一档。
- **建议修法**：把轻量成功（读剪贴板/读文件）统一为 Snackbar（`ImportScreen.kt` 已有 `snackbarHostState`），删除 `ImportSuccessStrip`；`PromptDialog` 的加载改 `LoadingState(compact = true)`；`CloudProfileEditorBlocks:80` 的探测进度同理。失败卡「白卡 + 错误头部条」是任务书明确合法的形态，**保留不要改**。
- **证据**：`grep -rn 'ImportSuccessStrip'` → 仅 `ImportMessages.kt:119` 定义 + `ImportInputPane.kt:124` 调用；`grep -rn 'CircularProgressIndicator' feature/` → 4 处（含 1 处 `PrimaryButton` 内合法）。

### VA-15 · P1 · `feature/imports/ImportContent.kt:169-183`、`imports/cloud/CloudImportOverlays.kt:87-115`、`roster/cloud/CloudRosterOverlays.kt:97-124`、`cloudsettings/CloudOcrSettingsScreen.kt:150` · 确定违反
- **现象**：`ConfirmDialog` 被用于**可逆/纯信息**操作：导入重复战报提示（可取消、可保留新记录）、云端上传隐私确认（取消即无副作用）、「无配置 → 去设置」（纯导航引导）、删除云端供应商配置（删除配置可重建，且 §16 白名单未列）。任务书给的不可逆白名单是「清空 / 恢复备份 / 批量硬替换 / 删除战报 / 移出」。
- **冲突**：§16「可逆操作是否给了 Undo 而不是弹窗」、调研 U-18「撤销优先于确认：可逆 → 立即执行 + Snackbar Undo；不可逆才 Dialog」、`README.md §7 P1-3`「`ConfirmDialog` 白名单化 + 撤销统一」。
- **建议修法**：隐私确认与「去设置」改 `AlertDialog` 的**信息型**变体（或抽 `InfoDialog`，2 页复用 + 浅/深 Preview + 测试），语义上不再是「危险确认」；重复导入提示改为预览页内的 `StatusChip(Warning)` + 行内说明，不打断；删除供应商配置若确实不可逆，需把该项补进 §16 白名单文档（与 PRD 口径同步），否则给 Undo。
- **证据**：
  ```
  ImportContent.kt:171 ConfirmDialog(title = imports_duplicate_title, …)
  CloudImportOverlays.kt:87,106 / CloudRosterOverlays.kt:97,116
  CloudOcrSettingsScreen.kt:150 ConfirmDialog(title = cloud_delete_title, …)
  ```

### VA-16 · P1 · `feature/backup/BackupImportDialogs.kt:32`、`identity/IdentityDangerDialogs.kt:49,165` · 确定违反
- **现象**：**不可逆白名单内**的「清空后导入」（`ClearImportDialog`）与「成员合并」（`IdentityMergeDialog`）用的是裸 `AlertDialog` 自绘，而非 `ConfirmDialog`；`IdentityDangerDialogs.kt:191` 还用了裸 `HorizontalDivider()`（唯一一处，其余 30+ 处都走 `SectionDivider`）。
- **冲突**：§8「ConfirmDialog｜不可逆操作确认」、AGENTS.md §5「危险操作用 `ConfirmDialog` 并写清影响面」、§15.9。
- **建议修法**：`ClearImportDialog` / `IdentityMergeDialog` 保留各自复杂的输入/影响面内容，但把外壳统一为 `ConfirmDialog`（可给 `ConfirmDialog` 增加可选 `content: @Composable () -> Unit` 槽，属公共组件变更需补 Preview + 测试）；`HorizontalDivider()` → `SectionDivider()`。
- **证据**：`grep -rn 'AlertDialog(' feature/backup feature/identity` → `BackupImportDialogs.kt:32`、`IdentityDangerDialogs.kt:49,165`、`IdentityDialogs.kt:98`；`DataManagementScreen.kt:273-280` 调用 `ClearImportDialog`。

### VA-17 · P1 · 全项目 · 确定违反（客观事实，非审美）
- **现象**：`grep -rniE 'animate|Animated|Haptic|tween\(|spring\(|Crossfade|infiniteTransition|ANIMATOR_DURATION' app/src/main/java/com/cocwar/next` → **0 命中**（`Arrangement.SpaceBetween` 里的 `Between` 不是动效）；`LocalCocWarMotion` 不存在。调研 §7 P0-5 / U-20 要求的「按压反馈 / 状态切换淡入 / 全局开关」仍**一条未落地**。
- **冲突**：调研 U-20「动效…必须有全局开关」、`README.md §7 P0-5`（已被列为 P0 但未实现）；§10.2「所有可交互组件都应提供适当反馈 / 动画保持克制」。注意 **spec §10.2 只写「动画保持克制」、§15 未把「零动效」列为禁止**，所以这条按「调研总纲已定 P0 但未落地」记 P1，**不是 spec 硬红线违规**。
- **建议修法**：按 `README.md §7 P0-5` 的最小集做 `LocalCocWarMotion`（时长/缓动 token + `enabled` 读系统 animator scale），只加按压 scale 0.97/100ms、状态切换淡入 120–160ms、保存/删除/撤销各一次轻触感；Preview 默认 `enabled=false`。
- **证据**：`grep -rniE 'animate|haptic|tween\(|spring\(' app/src/main/java/com/cocwar/next` → 无输出；`core/ui/theme/` 仅 Color/Type/Shape/Dimens/Theme 五个文件。

---

## 6. 组件复用（§8 / §17.5 / 报告 §8 遗留表）

任务书要求「找 3 份以上重复的私有实现」。清点结果：

| 重复簇 | 实例 | 复用页数 | 判定 |
| --- | --- | --- | --- |
| 步骤条 | `imports/ImportStepTrail.kt:67-115` vs `backup/BackupStepTrail.kt:83-131`（两份 `_StepRow` 除函数名外逐行同构：同样的 `chipHeight`、`SectionDivider(width = x2)`、`iconLarge` 圆点、`CocWarNumericStyles.label`、active 配色、读屏 `stateDescription`） | 2 | ✅ 满足「≥2 页复用」，建议收敛 |
| 设置/列表行 | `cloudsettings/CloudSettingsRows.kt:46-101` `CloudSettingsRow`、`identity/IdentityRows.kt:42-100` `IdentityListRow`、`settings/SettingsScreen.kt:238-317` `SettingsRow` | 3 | ✅ 三份同构（`rowSingleLine/rowTwoLine` + 32dp 图标容器 + `bodyLarge` + `bodySmall/textTertiary` + chevron） |
| 图标容器 | `CloudSettingsIconBox:105-129` / `IdentityIconBox:104-124` / `SettingsScreen.kt:271-284` 内联 `Box` | 3 | ✅ 三份同构（`size(x7)` + `surfaceSecondary` + `inset`），仅图标 16dp vs 20dp 不同 |
| 进度遮罩 | `imports/cloud/CloudImportOverlays.kt:119-151` vs `roster/cloud/CloudRosterOverlays.kt:154-186` | 2 | ✅ 逐行同构（`scrim 0.32` + `cardEmphasis` + `LoadingState`） |
| 数字格 | `stats/StatsMetricCell.kt` vs `season/SeasonMembers.kt:113-147` | 2 | ✅ 同构（供 VA-11 一起收敛） |
| 失败卡 | `imports/ImportMessages.kt:68-110` vs `backup/BackupMessages.kt:87-121` vs `backup/BackupImportPreviewPane.kt:123-155` | 3 | ✅ 同构「白卡 + 错误头部」（但任务书说此形态合法，**保留**） |
| 数字列 | `EventDetailStatsCard.StatPair` vs `EventDetailMemberTable` 列头/行 | 2 | ✅ 可随 VA-11 收敛 |

### VA-18 · P2 · 上表前 5 簇 · 确定违反
- **现象**：`UI重构-v2.0-报告.md §8` 已自列「步骤条两份私有实现可收敛 `StepTrail.kt`」「设置型行三份私有实现可收敛 `SettingsRow.kt`」，但本轮未落地；加上进度遮罩/数字格共 5 簇。
- **冲突**：§8「所有高频、重复使用的 UI 组件必须统一实现 / 避免每页重复实现相同视觉元素」、§17.5「不允许在不同页面重复实现相同组件」、§15.9。
- **建议修法**：按优先级收敛 ① `core/ui/components/StepTrail.kt`（2 页）② `SettingsRow.kt`（3 页，需容纳 `danger`/`leading`/`trailing`/`selectionRole` 四个变体，**注意 §8「不要把组件做成几十个参数的万能组件」**，建议拆 `SettingsRow` + `SettingsIconBox` 两个）③ `ProgressOverlay.kt`（2 页）④ `NumericValue`/`MetricCell`（与 VA-11 合并）。**每一条都必须同批补浅/深 Preview + 测试**（§8 硬性前提），否则不要动。
- **证据**：`diff <(sed -n '78,115p' ImportStepTrail.kt) <(sed -n '94,131p' BackupStepTrail.kt)` 仅函数名与注释不同；`grep -rn 'fun .*Row(' feature/{cloudsettings,identity,settings}` → 三份定义。

### VA-19（P3 观察） · `feature/guide/GuideScreen.kt:157-201` 的 `GuideStepRow` 与上述三份设置行形态接近但语义是「步骤说明」，**是否并入 `SettingsRow` 需产品确认**；`identity/IdentityDangerDialogs.kt:191` 裸 `HorizontalDivider()` 是单点不一致，改 `SectionDivider()` 即可（已在 VA-16 建议内）。

---

## 7. 反模式对照、导航与交互（§6 / §10 / §15）

- **§6 导航**：`AppBottomBar.kt:50-58` 枚举**只有 4 个 tab**，`ImportAction` 是第 3 槽动作、不参与选中态 ✅；容器 72dp、`navigationBarsPadding()`、`SectionDivider` 顶线、中心 44dp 圆 + `textTertiary` 标签 ✅；五个标签 `Arrangement.Bottom` + 8dp 留白共享基线 ✅；**6 个以上/3 个以下槽位 = 0** ✅。
- **§10.3.1 手势不是唯一入口**：战报删除 = 左滑（`EventListItems.kt:142-175`）+ 详情页顶栏红色删除（`EventDetailScreen.kt:182`）；花名册移出 = 左滑（`RosterList.kt:138`）+ 成员详情弹层红字（`RosterDialogs.kt`）；滑过阈值 `confirmValueChange` 拦住 + `ConfirmDialog` + `dismissState.reset()` ✅。
- **§15.12「把所有操作塞进右上角更多菜单」**：`DataManagementScreen.kt:185-193` 的溢出菜单只有「清空导入」1 项、`IdentityMemberTab.kt:162` 2 项、`ImportContent.kt:225` 为提示词入口、云设置下拉为选择控件 —— **不构成「塞进所有操作」**，符合。
- **§15.2 / 15.3**：`grep -rniE 'shadowElevation|tonalElevation|Brush\.|linearGradient|radialGradient|blur\(' app/src/main/java` → 0 命中；无阴影堆叠、无渐变/玻璃拟态 ✅。
- **§15.11 仅用颜色区分状态**：`StatusChip` 必带 `label` 文字 + 可选图标；`StarRating` 实心/空心轮廓双编码；`EventDetailMemberTable.relationColor` 同时给 ↑/—/↓ 箭头文字 ✅。
- **§15.15 第三档灰写正文**：`EventDetailMemberTable.kt:69-70`（成员表空态 `bodyMedium` + `textTertiary`）、`CloudSettingsComponents.kt:107-108` 是两处边界用例；`textTertiary` 在 feature 层共 66 处，绝大多数是 `bodySmall`/`labelSmall` 辅助信息（合法）。第三档灰对比度已由 `DesignTokenTest` 21 条锁到 ≥4.5:1，属**待真机确认可读性**而非确定违反（P3）。

---

## 8. 规范 §15 十六条对照表

> 判定口径：**符合** = 全量 grep/read 未发现反例；**违反** = 给出文件:行号；**待确认** = 需真机/运行时/文档澄清。

| # | 禁止项 | 判定 | 证据 / 违反位置 |
| --- | --- | --- | --- |
| 1 | 卡片套卡片超过两层 | **符合** | 裸 `Card(` = 0；42 处 `SectionCard` 无互相嵌套；22 处 `Surface` 逐条归类见 §2 |
| 2 | 阴影堆叠表达层级（tonal + shadow） | **符合** | `shadowElevation`/`tonalElevation`/`Brush` 全项目 0 命中 |
| 3 | 大面积渐变 / 玻璃拟态 / 发光边缘 | **符合** | 同上；`StarRating` 为纯 `Canvas` 无发光 |
| 4 | 满屏绿色 / 草木纸感旧主题 | **符合** | `Color.kt` 全中性白 + 蓝；success `#067647` 只经 `StatusChip`/`StatItem` |
| 5 | 每条数据包一张卡 / 卡里再包卡 | **符合** | `ImportPreviewPane.kt:153-160`、`BackupImportPreviewPane.kt:199-207`、`RosterList.kt:78-87` 均为无卡行 + `SectionDivider` |
| 6 | 后台管理式密集表格（成员表除外） | **符合** | 唯一表格 `EventDetailMemberTable` 有列头 + 列对齐 + 1px 线 |
| 7 | 无意义 KPI 卡片平铺，一屏 >4 张白卡 | **待确认** | `DataManagementOverviewPane.kt:59-63` 5 张 + 提醒 Banner；均为真实分组，§4.4 用词是「建议」，属审美判断（§9-A1） |
| 8 | 高频使用金色 / 红色 / 荧光色 | **违反** | `GuideScreen.kt:118-136, 203-223`（35 个彩色徽标 + warning 整块）；`CloudSettingsRows.kt:117` |
| 9 | 各页面自定按钮 / 标签 / 圆角 / 间距 | **违反** | `EventListEmptyState.kt:114,120,123` 裸 Button；`PromptDialog.kt:43` `10.dp`；VA-06 两套区块间距；VA-18 五簇重复实现 |
| 10 | 为视觉效果牺牲数字可读性 | **符合** | `DesignTokenTest` 21/21（v2.0 报告 §6）；文字对比度 ≥4.5、星色 3.42:1 |
| 11 | 仅用颜色区分成员状态 | **符合** | `StatusChip` 文字必填、`StarRating` 实心/空心、关系箭头 ↑—↓ |
| 12 | 所有操作塞进右上角更多菜单 | **符合** | 4 处 `DropdownMenu` 均 1–2 项，主操作在内容流/底栏 |
| 13 | 滑动手势作为唯一方式 | **符合** | 详情页顶栏 + 成员详情弹层为可见替代入口（§10.3.1） |
| 14 | 硬编码颜色 / 字号 / 圆角 / 间距 | **违反** | `PromptDialog.kt:43,83` 等 8 处裸 dp（VA-07）；色/字号/圆角本身 0 命中 ✅；`MonthPickerDialog.kt:11` 未用 import |
| 15 | 第三档灰写正文 / 关键数据 | **待确认** | `EventDetailMemberTable.kt:69-70`、`CloudSettingsComponents.kt:107-108`；对比度已达标，需真机读感确认 |
| 16 | 底部导航 6 个以上或 3 个以下槽位 | **符合** | `AppBottomBar.kt:102-106` 固定 5 槽，枚举 4 tab + 1 动作 |

---

## 9. 审美建议（**不是缺陷**，不计入统计、不建议为此改代码）

- **A1** 数据管理概览页 5 张白卡分组偏碎，可考虑把「备份范围 + 本机数据」合并为一张卡内的两行（`InsetContainer` 或 `SectionDivider`）。但现有 5 组都有独立标题与动作，§4.4 只写「建议 ≤4」，**不判违反**。
- **A2** 首页 `HomeScreen.kt:116,118` 用 `Spacer(x5)` + `Spacer(x6)` 手工分段，视觉节奏与 `spacedBy` 页面略有差异；统一成 VA-06 的语义间距会更好看，但当前无规范条款冲突。
- **A3** 深色模式下 `surfaceContainerHigh/Highest` 在浅色同为纯白（`Color.kt:230-231`），Dialog 与页面边界只靠一档阴影；调研 §7 P0-4 曾建议补档位。v2.0 报告已明确「浅色浮层用白 + 阴影（只有一种手段）」，**符合 §11.11**，不要再改。
- **A4** 导入/备份两份失败卡的头部条高度、`StatusChip` 位置略有差异，可视觉上再对齐；形态本身合法。
- **A5** `ImportRowCard` / `BackupConflictCard` 类名仍带 `Card` 但已是无卡行，改名能减少误读；纯命名，无视觉影响。
- **A6** 使用说明页每个步骤都编号，信息密度偏高；若改为「仅词条编号」会留白更多。但这是内容编排偏好，**不要**与 VA-01 的颜色缺陷混为一谈。

---

## 10. 已做对、不要改（≥5 条）

1. **`colorScheme.secondary` / `tertiary` 全项目 0 引用**：`Color.kt:212,216` 只是把 M3 角色映射到 `accent`/`warning` 防止默认紫，业务层没有把它们当彩色强调取用；§2.2「唯一强调色」守住了。
2. **星数琥珀只在图形层**：`grep -rn 'colors.star'` 唯一命中 `StarRating.kt:80` 的 `Canvas`；`StarRating` 同时做实心/空心轮廓 + `CocWarNumericStyles.label` 计数 + 语义描述，符合 §5.3 与 §2.2 规则 6。
3. **卡片最多两层 + 逐行卡片已拆除**：裸 `Card(` = 0；`SectionCard` → `InsetContainer`/`SectionDivider` 结构清晰；`ImportPreviewPane`、`BackupImportPreviewPane`、`RosterList`、`SeasonScreen`、`StatsOverviewView` 全部「一张白卡 + 无卡行 + 1px 线，末行不画线」，符合 §4.4 / §15.5。
4. **`errorContainer` 头部条 / 成功条 / 背景 `Surface` 的用法合法**：`ImportMessages.kt:83`、`BackupMessages.kt:99`、`BackupImportPreviewPane.kt:127` 是白卡内错误头部条，不是整卡染红（注释里明确写了理由）；`RosterList.kt:138` / `EventListItems.kt:150` 是 §10.3.1 允许的左滑背景。**任务书点名的合法项，不要「修」掉**。
5. **字距全部走 `Type.kt`、feature 层 `letterSpacing` = 0**：11 档 tracking（-0.6 … +0.2）集中在 `Type.kt:17-95`；feature 层 `fontSize` = 0、`Color(0x…)` = 0、`RoundedCornerShape(N.dp)` = 0、裸 `TopAppBar` = 0，`DesignTokenGuardTest` 5 条守卫有效。
6. **数字等宽在三处关键表格做到了完整三件套**：`EventDetailStatsCard.kt:143-148`、`EventDetailMemberTable.kt:104-200`、`EventListItems.kt:315-326`（数字 + 独立弱化单位 `星`）；`StatItem.kt:80-86` 的单位 `Spacer(x1)` + `bodySmall/textSecondary` 是正确范例，改 VA-12 时应向它对齐而不是另造一套。
7. **5 槽底栏与手势可见替代入口**：`AppBottomBar.kt:50-58, 102-106, 137-140, 194-203` 完全按 §6.1（72dp / 底部对齐 / 44dp 中心圆 / `textTertiary` 标签 / 不参与选中态）；删除战报与移出花名册都保留左滑之外的可见入口 + `ConfirmDialog` + 撤销 Snackbar，符合 §10.3.1 / §16。
8. **零渐变 / 零阴影 / 零玻璃拟态**：`shadowElevation`、`tonalElevation`、`Brush.*`、`blur(` 全项目 0；层级靠面差 + 1px `outlineVariant`，符合 §11.11 / §15.2 / §15.3。
9. **多数页面正确复用空/加载/错误三态与公共组件**：`StatsScreen`、`SeasonScreen`、`RosterScreen`、`IdentityScreen`、`CloudOcrSettingsScreen`、`ScreenshotGalleryScreen`、`HomeScreen`、`EventDetailScreen` 都走 `LoadingState`/`EmptyState`/`ErrorState`；`AppTopBar` / `SectionHeader` / `StatusChip` / `PrimaryButton` / `SecondaryButton` 覆盖率高（`grep` 105 处公共组件调用）。
10. **`ConfirmDialog` 在核心不可逆路径上用对了**：删除战报（`EventDetailDialogs.kt:73`、`EventListScreen.kt:198`）、移出花名册（`RosterDialogs.kt:213`）都写清影响面 + 危险语气；问题只在于「白名单外多用 + 白名单内少用」的两端（VA-15 / VA-16）。

---

## 11. 复核方式与边界

- **本次未做**：未跑 gradle / 未跑测试 / 未改任何源码；未读取 `../coc-tool/` 或任何历史实现；未做真机截图（§8 中标「待确认」的 4 项需 320dp 浅/深各一张截图复核）。
- **不确定项清单**：① 云端 OCR 编辑页运行时「一屏彩色 >3」（VA-05）；② 第三档灰写正文的真机可读性（§15.15）；③ 一屏 5 张白卡是否算「平铺」（§15.7）；④ 原图缩略图胶囊圆角是否算混用（VA-09）；⑤ 规范**版本号标签不一致**：文件头 `v2.0`，正文已含 v2.1 期条款，任务书与同目录 `06-ui-audit-2026-11.md` 均称 v2.1，建议 lead 统一文件头，避免后续审查各引一版。
- **建议修复顺序**：P0 VA-01 → P1 VA-13/VA-14/VA-15/VA-16（状态与确认白名单，可同批改） → P1 VA-06/VA-07/VA-11/VA-12（token 与数字，需动公共组件 + 补 Preview/测试） → P1 VA-17（动效最小集，需新 `LocalCocWarMotion` + 文档同步） → P2 VA-02/03/04/08/10/18。
- **改动纪律提醒**：任何收敛到 `core/ui/components/` 的新组件，都必须同批满足 §8「≥2 页复用 + 浅/深 Preview + 测试」；本报告只做审查与建议，**不含实现**。
